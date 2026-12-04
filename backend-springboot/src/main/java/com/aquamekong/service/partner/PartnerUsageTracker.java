package com.aquamekong.service.partner;

import com.aquamekong.repository.partner.PartnerApiUsageDailyRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Đếm lượt dùng theo ngày trong bộ nhớ và ghi gộp định kỳ xuống PostgreSQL,
 * tránh ghi DB trên từng request GET của đối tác.
 */
@Slf4j
@Service
public class PartnerUsageTracker {

    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final PartnerApiUsageDailyRepository usageRepository;
    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    private final ConcurrentHashMap<Long, DailyState> states = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<PendingDelta> rolloverQueue = new ConcurrentLinkedQueue<>();

    @Autowired
    public PartnerUsageTracker(PartnerApiUsageDailyRepository usageRepository, NamedParameterJdbcTemplate jdbc) {
        this(usageRepository, jdbc, Clock.system(ZONE));
    }

    PartnerUsageTracker(PartnerApiUsageDailyRepository usageRepository, NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.usageRepository = usageRepository;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record DailyConsumeResult(boolean allowed, long remainingToday, long retryAfterSeconds) {
    }

    private record PendingDelta(long keyId, LocalDate date, long requests, long rateLimited, OffsetDateTime lastUsedAt) {
    }

    private static final class DailyState {
        LocalDate date;
        long dbBase;
        long pendingRequests;
        long pendingRateLimited;
        OffsetDateTime lastUsedAt;

        DailyState(LocalDate date, long dbBase) {
            this.date = date;
            this.dbBase = dbBase;
        }
    }

    public DailyConsumeResult tryConsumeDaily(long keyId, int dailyQuota) {
        Instant now = clock.instant();
        LocalDate today = now.atZone(ZONE).toLocalDate();
        DailyState state = stateFor(keyId, today);
        synchronized (state) {
            rolloverIfNewDay(keyId, state, today);
            long used = state.dbBase + state.pendingRequests;
            if (used >= dailyQuota) {
                state.pendingRateLimited++;
                return new DailyConsumeResult(false, 0, secondsUntilMidnight(now, today));
            }
            state.pendingRequests++;
            state.lastUsedAt = now.atZone(ZONE).toOffsetDateTime();
            long remaining = Math.max(0, dailyQuota - (state.dbBase + state.pendingRequests));
            return new DailyConsumeResult(true, remaining, 0);
        }
    }

    public void recordMinuteRateLimited(long keyId) {
        LocalDate today = clock.instant().atZone(ZONE).toLocalDate();
        DailyState state = stateFor(keyId, today);
        synchronized (state) {
            rolloverIfNewDay(keyId, state, today);
            state.pendingRateLimited++;
        }
    }

    public long pendingRequestsToday(long keyId) {
        LocalDate today = clock.instant().atZone(ZONE).toLocalDate();
        DailyState state = states.get(keyId);
        if (state == null) return 0;
        synchronized (state) {
            return state.date.equals(today) ? state.pendingRequests : 0;
        }
    }

    public long pendingRateLimitedToday(long keyId) {
        LocalDate today = clock.instant().atZone(ZONE).toLocalDate();
        DailyState state = states.get(keyId);
        if (state == null) return 0;
        synchronized (state) {
            return state.date.equals(today) ? state.pendingRateLimited : 0;
        }
    }

    @Scheduled(fixedDelayString = "${app.partner.usage-flush-interval-ms:30000}")
    public void scheduledFlush() {
        flush();
    }

    @PreDestroy
    public void onShutdown() {
        flush();
    }

    public void flush() {
        LocalDate today = clock.instant().atZone(ZONE).toLocalDate();
        List<PendingDelta> batch = new ArrayList<>();

        PendingDelta rolled;
        while ((rolled = rolloverQueue.poll()) != null) {
            batch.add(rolled);
        }

        for (Map.Entry<Long, DailyState> entry : states.entrySet()) {
            long keyId = entry.getKey();
            DailyState state = entry.getValue();
            synchronized (state) {
                if (state.pendingRequests > 0 || state.pendingRateLimited > 0) {
                    batch.add(new PendingDelta(keyId, state.date, state.pendingRequests, state.pendingRateLimited, state.lastUsedAt));
                    state.dbBase += state.pendingRequests;
                    state.pendingRequests = 0;
                    state.pendingRateLimited = 0;
                    state.lastUsedAt = null;
                }
                if (!state.date.equals(today) && state.pendingRequests == 0 && state.pendingRateLimited == 0) {
                    states.remove(keyId, state);
                }
            }
        }

        if (batch.isEmpty()) return;

        try {
            persistBatch(batch);
        } catch (RuntimeException e) {
            log.warn("Ghi gộp lượt dùng Partner API thất bại, giữ lại trong bộ nhớ để thử lượt sau: {}", e.getMessage());
            rolloverQueue.addAll(batch);
        }
    }

    private void persistBatch(List<PendingDelta> batch) {
        MapSqlParameterSource[] usageParams = batch.stream()
                .map(d -> new MapSqlParameterSource()
                        .addValue("keyId", d.keyId())
                        .addValue("usageDate", d.date())
                        .addValue("reqCount", d.requests())
                        .addValue("limitedCount", d.rateLimited()))
                .toArray(MapSqlParameterSource[]::new);

        jdbc.batchUpdate("""
                INSERT INTO partner_api_usage_daily (api_key_id, usage_date, request_count, rate_limited_count, updated_at)
                VALUES (:keyId, :usageDate, :reqCount, :limitedCount, NOW())
                ON CONFLICT (api_key_id, usage_date) DO UPDATE
                SET request_count      = partner_api_usage_daily.request_count + EXCLUDED.request_count,
                    rate_limited_count = partner_api_usage_daily.rate_limited_count + EXCLUDED.rate_limited_count,
                    updated_at         = NOW()
                """, usageParams);

        MapSqlParameterSource[] lastUsedParams = batch.stream()
                .filter(d -> d.lastUsedAt() != null)
                .map(d -> new MapSqlParameterSource()
                        .addValue("keyId", d.keyId())
                        .addValue("lastUsedAt", d.lastUsedAt()))
                .toArray(MapSqlParameterSource[]::new);

        if (lastUsedParams.length > 0) {
            jdbc.batchUpdate("""
                    UPDATE partner_api_keys
                    SET last_used_at = CASE
                        WHEN last_used_at IS NULL OR last_used_at < :lastUsedAt THEN :lastUsedAt
                        ELSE last_used_at
                    END
                    WHERE id = :keyId
                    """, lastUsedParams);
        }
    }

    private DailyState stateFor(long keyId, LocalDate today) {
        return states.computeIfAbsent(keyId, id -> {
            long base = usageRepository.findByApiKeyIdAndUsageDate(id, today)
                    .map(u -> u.getRequestCount())
                    .orElse(0L);
            return new DailyState(today, base);
        });
    }

    private void rolloverIfNewDay(long keyId, DailyState state, LocalDate today) {
        if (state.date.equals(today)) return;
        if (state.pendingRequests > 0 || state.pendingRateLimited > 0) {
            rolloverQueue.add(new PendingDelta(keyId, state.date, state.pendingRequests, state.pendingRateLimited, state.lastUsedAt));
        }
        state.date = today;
        state.dbBase = usageRepository.findByApiKeyIdAndUsageDate(keyId, today)
                .map(u -> u.getRequestCount())
                .orElse(0L);
        state.pendingRequests = 0;
        state.pendingRateLimited = 0;
        state.lastUsedAt = null;
    }

    private static long secondsUntilMidnight(Instant now, LocalDate today) {
        Instant nextMidnight = today.plusDays(1).atStartOfDay(ZONE).toInstant();
        return Math.max(1L, nextMidnight.getEpochSecond() - now.getEpochSecond());
    }
}

