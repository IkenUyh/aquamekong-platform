package com.aquamekong.service.partner;

import com.aquamekong.service.partner.PartnerUsageTracker.DailyConsumeResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Giới hạn lượt gọi theo phút trong bộ nhớ (phù hợp backend chạy một instance trên EC2)
 * kết hợp kiểm tra hạn mức ngày qua {@link PartnerUsageTracker}.
 */
@Service
public class PartnerRateLimiter {

    private final PartnerUsageTracker usageTracker;
    private final Clock clock;
    private final ConcurrentHashMap<Long, MinuteWindow> windows = new ConcurrentHashMap<>();

    @Autowired
    public PartnerRateLimiter(PartnerUsageTracker usageTracker) {
        this(usageTracker, Clock.systemUTC());
    }

    PartnerRateLimiter(PartnerUsageTracker usageTracker, Clock clock) {
        this.usageTracker = usageTracker;
        this.clock = clock;
    }

    public record RateLimitResult(
            boolean allowed,
            int minuteLimit,
            int minuteRemaining,
            long minuteResetEpoch,
            int dailyLimit,
            long dailyRemaining,
            long retryAfterSeconds,
            String limitReason
    ) {
    }

    private static final class MinuteWindow {
        long epochMinute;
        int count;

        MinuteWindow(long epochMinute) {
            this.epochMinute = epochMinute;
        }
    }

    public RateLimitResult checkAndConsume(long keyId, int limitPerMinute, int dailyQuota) {
        Instant now = clock.instant();
        long epochSeconds = now.getEpochSecond();
        long currentMinute = epochSeconds / 60;
        long resetEpoch = (currentMinute + 1) * 60;
        long secondsToNextMinute = Math.max(1L, resetEpoch - epochSeconds);

        MinuteWindow window = windows.computeIfAbsent(keyId, id -> new MinuteWindow(currentMinute));
        synchronized (window) {
            if (window.epochMinute != currentMinute) {
                window.epochMinute = currentMinute;
                window.count = 0;
            }
            if (window.count >= limitPerMinute) {
                usageTracker.recordMinuteRateLimited(keyId);
                return new RateLimitResult(false, limitPerMinute, 0, resetEpoch,
                        dailyQuota, Math.max(0, dailyQuota - usageTracker.pendingRequestsToday(keyId)),
                        secondsToNextMinute, "MINUTE");
            }
            DailyConsumeResult daily = usageTracker.tryConsumeDaily(keyId, dailyQuota);
            if (!daily.allowed()) {
                return new RateLimitResult(false, limitPerMinute, Math.max(0, limitPerMinute - window.count), resetEpoch,
                        dailyQuota, 0, daily.retryAfterSeconds(), "DAILY");
            }
            window.count++;
            int minuteRemaining = Math.max(0, limitPerMinute - window.count);
            return new RateLimitResult(true, limitPerMinute, minuteRemaining, resetEpoch,
                    dailyQuota, daily.remainingToday(), 0, null);
        }
    }

    @Scheduled(fixedDelay = 300_000L)
    public void evictStaleWindows() {
        long cutoffMinute = (clock.instant().getEpochSecond() / 60) - 5;
        windows.entrySet().removeIf(entry -> {
            MinuteWindow window = entry.getValue();
            synchronized (window) {
                return window.epochMinute < cutoffMinute;
            }
        });
    }
}

