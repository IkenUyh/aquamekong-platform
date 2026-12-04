package com.aquamekong.service.partner;

import com.aquamekong.config.PartnerApiProperties;
import com.aquamekong.dto.partner.PartnerDtos.*;
import com.aquamekong.dto.watch.WatchDtos.Outlook;
import com.aquamekong.entity.partner.PartnerApiKey;
import com.aquamekong.entity.partner.PartnerApiKey.Plan;
import com.aquamekong.entity.partner.PartnerApiUsageDaily;
import com.aquamekong.entity.partner.PartnerWebhook;
import com.aquamekong.entity.station.Station;
import com.aquamekong.repository.partner.PartnerApiKeyRepository;
import com.aquamekong.repository.partner.PartnerApiUsageDailyRepository;
import com.aquamekong.repository.partner.PartnerWebhookRepository;
import com.aquamekong.repository.station.StationRepository;
import com.aquamekong.service.watch.StationWatchService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ quản trị API key đối tác, thống kê lượt dùng và webhook (chỉ ADMIN).
 */
@Service
@RequiredArgsConstructor
public class PartnerAdminService {

    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final PartnerApiKeyRepository keyRepository;
    private final PartnerApiUsageDailyRepository usageRepository;
    private final PartnerWebhookRepository webhookRepository;
    private final StationRepository stationRepository;
    private final StationWatchService stationWatchService;
    private final PartnerUsageTracker usageTracker;
    private final WebhookUrlValidator urlValidator;
    private final PartnerWebhookDispatcher webhookDispatcher;
    private final PartnerApiProperties properties;

    public DeveloperConfigDto developerConfig() {
        List<PlanInfoDto> plans = Arrays.stream(Plan.values())
                .map(p -> new PlanInfoDto(p, p.label(), p.defaultRateLimitPerMinute(), p.defaultDailyQuota()))
                .toList();
        return new DeveloperConfigDto(properties.isRawMeasurementsEnabled(), properties.getMaxExportDays(), plans);
    }

    @Transactional(readOnly = true)
    public List<PartnerKeyDto> listKeys() {
        List<PartnerApiKey> keys = keyRepository.findAllByOrderByCreatedAtDesc();
        if (keys.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now(ZONE);
        LocalDate sevenDaysAgo = today.minusDays(6);

        Map<Long, PartnerApiUsageDaily> todayByKey = usageRepository.findByUsageDate(today).stream()
                .collect(Collectors.toMap(u -> u.getApiKey().getId(), u -> u, (a, b) -> a));
        Map<Long, Long> last7DaysByKey = usageRepository.sumUsageByKeySince(sevenDaysAgo).stream()
                .collect(Collectors.toMap(
                        PartnerApiUsageDailyRepository.KeyUsageSummary::getApiKeyId,
                        PartnerApiUsageDailyRepository.KeyUsageSummary::getRequestCount,
                        Long::sum));
        List<Long> keyIds = keys.stream().map(PartnerApiKey::getId).toList();
        Map<Long, Long> webhookCounts = webhookRepository.countByApiKeyIdIn(keyIds).stream()
                .collect(Collectors.toMap(
                        PartnerWebhookRepository.KeyWebhookCount::getApiKeyId,
                        PartnerWebhookRepository.KeyWebhookCount::getTotal,
                        Long::sum));

        return keys.stream()
                .map(k -> {
                    PartnerApiUsageDaily todayRow = todayByKey.get(k.getId());
                    long pendingReq = usageTracker.pendingRequestsToday(k.getId());
                    long pendingLimited = usageTracker.pendingRateLimitedToday(k.getId());
                    long todayReq = (todayRow != null ? todayRow.getRequestCount() : 0L) + pendingReq;
                    long todayLimited = (todayRow != null ? todayRow.getRateLimitedCount() : 0L) + pendingLimited;
                    long last7Days = last7DaysByKey.getOrDefault(k.getId(), 0L) + pendingReq;
                    long webhooks = webhookCounts.getOrDefault(k.getId(), 0L);
                    return toKeyDto(k, todayReq, todayLimited, last7Days, webhooks);
                })
                .toList();
    }

    @Transactional
    public CreateKeyResponse createKey(CreateKeyRequest request, String adminUsername) {
        Plan plan = request.plan() != null ? request.plan() : Plan.FREE;
        int rateLimit = request.rateLimitPerMinute() != null
                ? request.rateLimitPerMinute() : plan.defaultRateLimitPerMinute();
        int dailyQuota = request.dailyQuota() != null
                ? request.dailyQuota() : plan.defaultDailyQuota();

        PartnerApiKeys.GeneratedKey generated = PartnerApiKeys.generateKey();
        PartnerApiKey entity = PartnerApiKey.builder()
                .name(request.name().trim())
                .contactEmail(trimToNull(request.contactEmail()))
                .plan(plan)
                .keyPrefix(generated.keyPrefix())
                .keyHash(generated.keyHash())
                .rateLimitPerMinute(rateLimit)
                .dailyQuota(dailyQuota)
                .active(true)
                .notes(trimToNull(request.notes()))
                .createdBy(adminUsername)
                .build();

        PartnerApiKey saved = keyRepository.save(entity);
        return new CreateKeyResponse(toKeyDto(saved, 0, 0, 0, 0), generated.rawKey());
    }

    @Transactional
    public PartnerKeyDto updateKey(Long id, UpdateKeyRequest request) {
        PartnerApiKey key = requireKey(id);
        if (request.name() != null && !request.name().isBlank()) {
            key.setName(request.name().trim());
        }
        if (request.contactEmail() != null) {
            key.setContactEmail(trimToNull(request.contactEmail()));
        }
        if (request.plan() != null) {
            key.setPlan(request.plan());
        }
        if (request.rateLimitPerMinute() != null) {
            key.setRateLimitPerMinute(request.rateLimitPerMinute());
        }
        if (request.dailyQuota() != null) {
            key.setDailyQuota(request.dailyQuota());
        }
        if (request.notes() != null) {
            key.setNotes(trimToNull(request.notes()));
        }
        PartnerApiKey saved = keyRepository.save(key);
        return singleKeyDto(saved);
    }

    @Transactional
    public PartnerKeyDto revokeKey(Long id) {
        PartnerApiKey key = requireKey(id);
        if (key.isActive()) {
            key.setActive(false);
            key.setRevokedAt(OffsetDateTime.now(ZONE));
            key = keyRepository.save(key);
        }
        return singleKeyDto(key);
    }

    @Transactional(readOnly = true)
    public List<UsageDayDto> usage(Long id, int days) {
        requireKey(id);
        int clampedDays = Math.max(1, Math.min(days, 90));
        LocalDate today = LocalDate.now(ZONE);
        LocalDate fromDate = today.minusDays(clampedDays - 1L);

        Map<LocalDate, PartnerApiUsageDaily> byDate = usageRepository
                .findByApiKeyIdAndUsageDateGreaterThanEqualOrderByUsageDateDesc(id, fromDate).stream()
                .collect(Collectors.toMap(PartnerApiUsageDaily::getUsageDate, u -> u, (a, b) -> a));

        long pendingReq = usageTracker.pendingRequestsToday(id);
        long pendingLimited = usageTracker.pendingRateLimitedToday(id);

        List<UsageDayDto> result = new ArrayList<>();
        for (int i = 0; i < clampedDays; i++) {
            LocalDate day = today.minusDays(i);
            PartnerApiUsageDaily row = byDate.get(day);
            long req = row != null ? row.getRequestCount() : 0L;
            long limited = row != null ? row.getRateLimitedCount() : 0L;
            if (day.equals(today)) {
                req += pendingReq;
                limited += pendingLimited;
            }
            if (req > 0 || limited > 0) {
                result.add(new UsageDayDto(day, req, limited));
            }
        }
        return result;
    }

    // ---- Quản lý webhook theo khoá ----

    @Transactional(readOnly = true)
    public List<PartnerWebhookDto> listWebhooks(Long keyId) {
        requireKey(keyId);
        return webhookRepository.findByApiKeyIdOrderByCreatedAtDesc(keyId).stream()
                .map(PartnerAdminService::toWebhookDto)
                .toList();
    }

    @Transactional
    public CreateWebhookResponse createWebhook(Long keyId, CreateWebhookRequest request) {
        PartnerApiKey key = requireKey(keyId);
        if (!key.isActive()) {
            throw new IllegalArgumentException("Không thể thêm webhook cho khoá đã thu hồi");
        }
        int maxWebhooks = Math.max(1, properties.getWebhook().getMaxWebhooksPerKey());
        if (webhookRepository.countByApiKeyId(keyId) >= maxWebhooks) {
            throw new IllegalArgumentException("Mỗi API key chỉ đăng ký được tối đa " + maxWebhooks + " webhook");
        }
        validateThresholds(request.threshold(), request.minThreshold());
        urlValidator.validate(request.url());
        Station station = stationRepository.findById(request.stationId())
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy trạm: " + request.stationId()));

        String secret = PartnerApiKeys.generateWebhookSecret();
        Outlook initialOutlook = StationWatchService.outlook(
                stationWatchService.snapshot(station.getId()),
                request.threshold(),
                request.minThreshold(),
                null,
                Instant.now());
        PartnerWebhook webhook = PartnerWebhook.builder()
                .apiKey(key)
                .station(station)
                .url(request.url().trim())
                .secret(secret)
                .threshold(request.threshold())
                .minThreshold(request.minThreshold())
                .active(true)
                .forecastExceeding(initialOutlook.exceeding())
                .riskUntil(initialOutlook.riskUntil())
                .build();

        PartnerWebhook saved = webhookRepository.save(webhook);
        return new CreateWebhookResponse(toWebhookDto(saved), secret);
    }

    @Transactional
    public PartnerWebhookDto updateWebhook(Long keyId, Long webhookId, UpdateWebhookRequest request) {
        PartnerWebhook webhook = requireWebhook(keyId, webhookId);
        if (request.url() != null && !request.url().isBlank()) {
            urlValidator.validate(request.url());
            webhook.setUrl(request.url().trim());
        }
        double nextThreshold = request.threshold() != null ? request.threshold() : webhook.getThreshold();
        Double nextMin = request.minThreshold() != null ? request.minThreshold() : webhook.getMinThreshold();
        validateThresholds(nextThreshold, nextMin);
        boolean thresholdChanged = nextThreshold != webhook.getThreshold()
                || !Objects.equals(nextMin, webhook.getMinThreshold());
        webhook.setThreshold(nextThreshold);
        webhook.setMinThreshold(nextMin);
        if (thresholdChanged) {
            Outlook outlook = StationWatchService.outlook(
                    stationWatchService.snapshot(webhook.getStation().getId()),
                    nextThreshold,
                    nextMin,
                    null,
                    Instant.now());
            webhook.setForecastExceeding(outlook.exceeding());
            webhook.setRiskUntil(outlook.riskUntil());
        }
        if (request.active() != null) {
            webhook.setActive(request.active());
        }
        return toWebhookDto(webhookRepository.save(webhook));
    }

    @Transactional
    public void deleteWebhook(Long keyId, Long webhookId) {
        PartnerWebhook webhook = requireWebhook(keyId, webhookId);
        webhookRepository.delete(webhook);
    }

    public WebhookTestResultDto testWebhook(Long keyId, Long webhookId) {
        PartnerWebhook webhook = requireWebhook(keyId, webhookId);
        return webhookDispatcher.sendTest(webhook);
    }

    private PartnerKeyDto singleKeyDto(PartnerApiKey key) {
        LocalDate today = LocalDate.now(ZONE);
        LocalDate sevenDaysAgo = today.minusDays(6);
        List<PartnerApiUsageDaily> rows = usageRepository
                .findByApiKeyIdAndUsageDateGreaterThanEqualOrderByUsageDateDesc(key.getId(), sevenDaysAgo);
        long pendingReq = usageTracker.pendingRequestsToday(key.getId());
        long pendingLimited = usageTracker.pendingRateLimitedToday(key.getId());
        long todayReq = pendingReq;
        long todayLimited = pendingLimited;
        long last7Days = pendingReq;
        for (PartnerApiUsageDaily row : rows) {
            last7Days += row.getRequestCount();
            if (row.getUsageDate().equals(today)) {
                todayReq += row.getRequestCount();
                todayLimited += row.getRateLimitedCount();
            }
        }
        long webhooks = webhookRepository.countByApiKeyId(key.getId());
        return toKeyDto(key, todayReq, todayLimited, last7Days, webhooks);
    }

    private PartnerApiKey requireKey(Long id) {
        return keyRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy API key đối tác: " + id));
    }

    private PartnerWebhook requireWebhook(Long keyId, Long webhookId) {
        return webhookRepository.findByIdAndApiKeyId(webhookId, keyId)
                .orElseThrow(() -> new EntityNotFoundException("Không tìm thấy webhook: " + webhookId));
    }

    private static void validateThresholds(double threshold, Double minThreshold) {
        if (threshold <= 0 || threshold > 40) {
            throw new IllegalArgumentException("Ngưỡng độ mặn phải nằm trong khoảng (0, 40]‰");
        }
        if (minThreshold != null && (minThreshold < 0 || minThreshold >= threshold)) {
            throw new IllegalArgumentException("Cận dưới phải lớn hơn hoặc bằng 0 và nhỏ hơn ngưỡng trên");
        }
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static PartnerKeyDto toKeyDto(
            PartnerApiKey k, long todayRequests, long todayRateLimited, long last7DaysRequests, long webhookCount) {
        return new PartnerKeyDto(
                k.getId(),
                k.getName(),
                k.getContactEmail(),
                k.getPlan(),
                k.getKeyPrefix(),
                k.getRateLimitPerMinute(),
                k.getDailyQuota(),
                k.isActive(),
                k.getRevokedAt(),
                k.getLastUsedAt(),
                k.getNotes(),
                k.getCreatedBy(),
                k.getCreatedAt(),
                todayRequests,
                todayRateLimited,
                last7DaysRequests,
                webhookCount
        );
    }

    private static PartnerWebhookDto toWebhookDto(PartnerWebhook w) {
        return new PartnerWebhookDto(
                w.getId(),
                w.getApiKey().getId(),
                w.getStation().getId(),
                w.getStation().getCode(),
                w.getStation().getName(),
                w.getUrl(),
                w.getThreshold(),
                w.getMinThreshold(),
                w.isActive(),
                w.isForecastExceeding(),
                w.getRiskUntil(),
                w.getLastDeliveredAt(),
                w.getLastStatusCode(),
                w.getLastError(),
                w.getCreatedAt()
        );
    }
}
