package com.aquamekong.service.partner;

import com.aquamekong.repository.partner.PartnerApiUsageDailyRepository;
import com.aquamekong.service.partner.PartnerRateLimiter.RateLimitResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PartnerRateLimiterTest {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    @Mock
    PartnerApiUsageDailyRepository usageRepository;

    @Mock
    NamedParameterJdbcTemplate jdbc;

    private static final class MutableClock extends Clock {
        private Instant current;

        MutableClock(Instant initial) {
            this.current = initial;
        }

        void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return VN;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    @Test
    void enforcesMinuteLimitAndResetsNextMinute() {
        MutableClock clock = new MutableClock(Instant.parse("2026-04-10T01:00:15Z"));
        when(usageRepository.findByApiKeyIdAndUsageDate(any(), any())).thenReturn(Optional.empty());
        PartnerUsageTracker tracker = new PartnerUsageTracker(usageRepository, jdbc, clock);
        PartnerRateLimiter limiter = new PartnerRateLimiter(tracker, clock);

        assertThat(limiter.checkAndConsume(1L, 2, 100).allowed()).isTrue();
        assertThat(limiter.checkAndConsume(1L, 2, 100).allowed()).isTrue();

        RateLimitResult blocked = limiter.checkAndConsume(1L, 2, 100);
        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.limitReason()).isEqualTo("MINUTE");
        assertThat(blocked.retryAfterSeconds()).isEqualTo(45L);
        assertThat(tracker.pendingRequestsToday(1L)).isEqualTo(2L);
        assertThat(tracker.pendingRateLimitedToday(1L)).isEqualTo(1L);

        clock.advanceSeconds(50);
        RateLimitResult nextMinute = limiter.checkAndConsume(1L, 2, 100);
        assertThat(nextMinute.allowed()).isTrue();
        assertThat(nextMinute.minuteRemaining()).isEqualTo(1);
    }

    @Test
    void enforcesDailyQuotaAndFlushesInBatches() {
        MutableClock clock = new MutableClock(Instant.parse("2026-04-10T01:00:00Z"));
        when(usageRepository.findByApiKeyIdAndUsageDate(any(), any())).thenReturn(Optional.empty());
        PartnerUsageTracker tracker = new PartnerUsageTracker(usageRepository, jdbc, clock);
        PartnerRateLimiter limiter = new PartnerRateLimiter(tracker, clock);

        assertThat(limiter.checkAndConsume(2L, 10, 2).allowed()).isTrue();
        assertThat(limiter.checkAndConsume(2L, 10, 2).allowed()).isTrue();

        RateLimitResult quotaExceeded = limiter.checkAndConsume(2L, 10, 2);
        assertThat(quotaExceeded.allowed()).isFalse();
        assertThat(quotaExceeded.limitReason()).isEqualTo("DAILY");
        assertThat(quotaExceeded.retryAfterSeconds()).isGreaterThan(0L);

        tracker.flush();
        verify(jdbc, times(2)).batchUpdate(anyString(), any(SqlParameterSource[].class));
        assertThat(tracker.pendingRequestsToday(2L)).isZero();
        assertThat(tracker.pendingRateLimitedToday(2L)).isZero();

        // Sang ngày mới không cần flush lại nếu chưa có request mới
        tracker.flush();
        verifyNoMoreInteractions(jdbc);
    }

    @Test
    void retainsPendingDeltasWhenFlushFails() {
        MutableClock clock = new MutableClock(Instant.parse("2026-04-10T01:00:00Z"));
        when(usageRepository.findByApiKeyIdAndUsageDate(any(), any())).thenReturn(Optional.empty());
        when(jdbc.batchUpdate(anyString(), any(SqlParameterSource[].class)))
                .thenThrow(new RuntimeException("DB tạm mất kết nối"))
                .thenReturn(new int[]{1});

        PartnerUsageTracker tracker = new PartnerUsageTracker(usageRepository, jdbc, clock);
        assertThat(tracker.tryConsumeDaily(3L, 100).allowed()).isTrue();

        tracker.flush(); // thất bại lần 1 -> giữ delta trong queue
        tracker.flush(); // thành công lần 2 -> ghi được delta
        verify(jdbc, times(3)).batchUpdate(anyString(), any(SqlParameterSource[].class));
    }
}

