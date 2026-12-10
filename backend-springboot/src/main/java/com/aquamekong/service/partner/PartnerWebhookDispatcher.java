package com.aquamekong.service.partner;

import com.aquamekong.config.PartnerApiProperties;
import com.aquamekong.dto.partner.PartnerDtos.WebhookTestResultDto;
import com.aquamekong.dto.watch.WatchDtos.Outlook;
import com.aquamekong.entity.partner.PartnerWebhook;
import com.aquamekong.repository.partner.PartnerWebhookRepository;
import com.aquamekong.service.watch.StationWatchService;
import com.aquamekong.service.watch.StationWatchService.StationSnapshot;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;

/**
 * Đẩy webhook đối tác trong cùng lượt {@code StationWatchJob}, dùng chung
 * {@link StationWatchService#outlook} và quy tắc chỉ báo khi trạng thái vượt ngưỡng đổi.
 * Mỗi webhook được bọc trong try/catch riêng để một webhook lỗi không làm hỏng cả lượt chạy.
 */
@Slf4j
@Service
public class PartnerWebhookDispatcher {

    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @FunctionalInterface
    public interface WebhookHttpSender {
        int post(URI uri, Map<String, String> headers, String body) throws IOException, InterruptedException;
    }

    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private final PartnerWebhookRepository webhookRepository;
    private final WebhookUrlValidator urlValidator;
    private final PartnerApiProperties properties;
    private final ObjectMapper objectMapper;
    private final WebhookHttpSender httpSender;
    private final Sleeper sleeper;

    @Autowired
    public PartnerWebhookDispatcher(
            PartnerWebhookRepository webhookRepository,
            WebhookUrlValidator urlValidator,
            PartnerApiProperties properties,
            ObjectMapper objectMapper) {
        this(webhookRepository, urlValidator, properties, objectMapper,
                defaultHttpSender(properties), Thread::sleep);
    }

    PartnerWebhookDispatcher(
            PartnerWebhookRepository webhookRepository,
            WebhookUrlValidator urlValidator,
            PartnerApiProperties properties,
            ObjectMapper objectMapper,
            WebhookHttpSender httpSender,
            Sleeper sleeper) {
        this.webhookRepository = webhookRepository;
        this.urlValidator = urlValidator;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpSender = httpSender;
        this.sleeper = sleeper;
    }

    private static WebhookHttpSender defaultHttpSender(PartnerApiProperties properties) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(500, properties.getWebhook().getConnectTimeoutMs())))
                // Chặn redirect tự động để tránh bị chuyển hướng sang địa chỉ nội bộ (SSRF)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        Duration readTimeout = Duration.ofMillis(Math.max(1000, properties.getWebhook().getReadTimeoutMs()));
        return (uri, headers, body) -> {
            HttpRequest.Builder req = HttpRequest.newBuilder(uri)
                    .timeout(readTimeout)
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            headers.forEach(req::header);
            HttpResponse<Void> response = client.send(req.build(), HttpResponse.BodyHandlers.discarding());
            return response.statusCode();
        };
    }

    public void check(Function<Long, StationSnapshot> snapshotLookup, Instant now) {
        List<PartnerWebhook> webhooks = webhookRepository.findActiveForDispatch();
        if (webhooks.isEmpty()) {
            return;
        }
        List<PartnerWebhook> toSave = new ArrayList<>();
        int deliveredCount = 0;

        for (PartnerWebhook webhook : webhooks) {
            try {
                Outlook outlook = StationWatchService.outlook(
                        snapshotLookup.apply(webhook.getStation().getId()),
                        webhook.getThreshold(),
                        webhook.getMinThreshold(),
                        webhook.getRiskUntil(),
                        now);

                boolean stateChanged = outlook.exceeding() != webhook.isForecastExceeding();
                boolean riskChanged = !Objects.equals(outlook.riskUntil(), webhook.getRiskUntil());
                if (!stateChanged) {
                    if (riskChanged) {
                        webhook.setRiskUntil(outlook.riskUntil());
                        toSave.add(webhook);
                    }
                    continue;
                }

                String eventType = outlook.exceeding() ? "salinity.threshold.exceeded" : "salinity.threshold.recovered";
                String payload = buildEventPayload(eventType, webhook, outlook, now);
                DeliveryOutcome outcome = deliverWithRetry(webhook.getUrl(), webhook.getSecret(), eventType, payload, now);

                webhook.setLastDeliveredAt(now.atZone(ZONE).toOffsetDateTime());
                webhook.setLastStatusCode(outcome.statusCode());
                webhook.setLastError(outcome.error());
                webhook.setRiskUntil(outlook.riskUntil());
                if (outcome.delivered()) {
                    // Chỉ đổi trạng thái đã báo khi đối tác nhận thành công để lỗi mạng tạm thời không làm mất cảnh báo
                    webhook.setForecastExceeding(outlook.exceeding());
                    deliveredCount++;
                }
                toSave.add(webhook);
            } catch (RuntimeException e) {
                log.warn("Bỏ qua webhook {} lượt này: {}", webhook.getId(), e.getMessage(), e);
            }
        }

        if (!toSave.isEmpty()) {
            webhookRepository.saveAll(toSave);
        }
        log.info("Webhook đối tác: đã gửi thành công {}/{} webhook đổi trạng thái", deliveredCount, toSave.size());
    }

    public WebhookTestResultDto sendTest(PartnerWebhook webhook) {
        Instant now = Instant.now();
        String eventType = "webhook.test";
        String payload = buildTestPayload(webhook, now);
        DeliveryOutcome outcome = deliverWithRetry(webhook.getUrl(), webhook.getSecret(), eventType, payload, now);
        webhook.setLastDeliveredAt(OffsetDateTime.now(ZONE));
        webhook.setLastStatusCode(outcome.statusCode());
        webhook.setLastError(outcome.error());
        webhookRepository.save(webhook);
        return new WebhookTestResultDto(outcome.delivered(), outcome.statusCode(), outcome.error());
    }

    private record DeliveryOutcome(boolean delivered, Integer statusCode, String error) {
    }

    private DeliveryOutcome deliverWithRetry(
            String rawUrl, String secret, String eventType, String payload, Instant now) {
        URI uri;
        try {
            // Phân giải DNS và kiểm tra lại ngay trước khi kết nối để chặn DNS rebinding
            uri = urlValidator.validate(rawUrl);
        } catch (IllegalArgumentException e) {
            return new DeliveryOutcome(false, null, truncateError(e.getMessage()));
        }

        long timestamp = now.getEpochSecond();
        String deliveryId = UUID.randomUUID().toString();
        String signature = WebhookSigner.sign(secret, timestamp, payload);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json; charset=UTF-8");
        headers.put("User-Agent", "AquaMekong-Webhook/1.0");
        headers.put("X-AquaMekong-Event", eventType);
        headers.put("X-AquaMekong-Delivery", deliveryId);
        headers.put("X-AquaMekong-Timestamp", String.valueOf(timestamp));
        headers.put("X-AquaMekong-Signature", signature);

        int maxAttempts = Math.max(1, properties.getWebhook().getMaxAttempts());
        long backoffMs = Math.max(0L, properties.getWebhook().getRetryBackoffMs());
        Integer lastStatus = null;
        String lastError = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                int status = httpSender.post(uri, headers, payload);
                lastStatus = status;
                if (status >= 200 && status < 300) {
                    return new DeliveryOutcome(true, status, null);
                }
                lastError = "HTTP " + status;
                // 4xx (trừ 429) là lỗi cấu hình phía đích -> không retry
                if (status >= 400 && status < 500 && status != 429) {
                    return new DeliveryOutcome(false, lastStatus, lastError);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new DeliveryOutcome(false, lastStatus, "Bị ngắt khi gửi webhook");
            } catch (IOException | RuntimeException e) {
                lastError = truncateError(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            }

            if (attempt < maxAttempts && backoffMs > 0) {
                try {
                    sleeper.sleep(backoffMs * attempt);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return new DeliveryOutcome(false, lastStatus, "Bị ngắt trong lúc chờ thử lại webhook");
                }
            }
        }
        return new DeliveryOutcome(false, lastStatus, lastError);
    }

    private String buildEventPayload(String eventType, PartnerWebhook webhook, Outlook outlook, Instant now) {
        Map<String, Object> station = new LinkedHashMap<>();
        station.put("id", webhook.getStation().getId());
        station.put("code", webhook.getStation().getCode());
        station.put("name", webhook.getStation().getName());
        station.put("province", webhook.getStation().getProvince());

        Map<String, Object> outlookMap = new LinkedHashMap<>();
        outlookMap.put("exceeding", outlook.exceeding());
        outlookMap.put("firstExceedDate", outlook.firstExceedDate());
        outlookMap.put("forecastMax", outlook.forecastMax());
        outlookMap.put("firstRiskDate", outlook.firstRiskDate());
        outlookMap.put("riskMax", outlook.riskMax());
        outlookMap.put("riskUntil", outlook.riskUntil());
        outlookMap.put("firstBelowDate", outlook.firstBelowDate());
        outlookMap.put("forecastMin", outlook.forecastMin());
        // Dữ liệu đo tức thời của cảm biến RYNAN chỉ đính kèm khi đã bật cờ cho phép dữ liệu thô
        if (properties.isRawMeasurementsEnabled()) {
            outlookMap.put("latestSalinity", outlook.latestSalinity());
            outlookMap.put("latestAt", outlook.latestAt());
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("event", eventType);
        root.put("triggeredAt", now.atZone(ZONE).toOffsetDateTime());
        root.put("webhookId", webhook.getId());
        root.put("threshold", webhook.getThreshold());
        root.put("minThreshold", webhook.getMinThreshold());
        root.put("station", station);
        root.put("outlook", outlookMap);
        return serialize(root);
    }

    private String buildTestPayload(PartnerWebhook webhook, Instant now) {
        Map<String, Object> station = new LinkedHashMap<>();
        station.put("id", webhook.getStation().getId());
        station.put("code", webhook.getStation().getCode());
        station.put("name", webhook.getStation().getName());

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("event", "webhook.test");
        root.put("triggeredAt", now.atZone(ZONE).toOffsetDateTime());
        root.put("webhookId", webhook.getId());
        root.put("threshold", webhook.getThreshold());
        root.put("minThreshold", webhook.getMinThreshold());
        root.put("station", station);
        root.put("message", "Thử kết nối webhook AquaMekong Partner API");
        return serialize(root);
    }

    private String serialize(Map<String, Object> body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Không thể tuần tự hoá payload webhook", e);
        }
    }

    private static String truncateError(String error) {
        if (error == null) return null;
        return error.length() > 500 ? error.substring(0, 500) : error;
    }
}

