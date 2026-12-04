package com.aquamekong.dto.partner;

import com.aquamekong.entity.partner.PartnerApiKey.Plan;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Các DTO cho Partner API, quản trị khoá/webhook và trang nhà phát triển. */
public final class PartnerDtos {

    private PartnerDtos() {
    }

    // ---- Quản trị khoá API (ADMIN) ----

    public record CreateKeyRequest(
            @NotBlank(message = "Tên đối tác không được để trống")
            @Size(max = 120, message = "Tên đối tác tối đa 120 ký tự")
            String name,
            @Email(message = "Email liên hệ không hợp lệ")
            @Size(max = 255)
            String contactEmail,
            Plan plan,
            @Min(value = 1, message = "Giới hạn theo phút tối thiểu là 1")
            @Max(value = 100_000, message = "Giới hạn theo phút tối đa 100.000")
            Integer rateLimitPerMinute,
            @Min(value = 1, message = "Hạn mức ngày tối thiểu là 1")
            @Max(value = 10_000_000, message = "Hạn mức ngày tối đa 10.000.000")
            Integer dailyQuota,
            @Size(max = 1000)
            String notes
    ) {
    }

    public record UpdateKeyRequest(
            @Size(min = 1, max = 120, message = "Tên đối tác từ 1 đến 120 ký tự")
            String name,
            @Email(message = "Email liên hệ không hợp lệ")
            @Size(max = 255)
            String contactEmail,
            Plan plan,
            @Min(value = 1, message = "Giới hạn theo phút tối thiểu là 1")
            @Max(value = 100_000, message = "Giới hạn theo phút tối đa 100.000")
            Integer rateLimitPerMinute,
            @Min(value = 1, message = "Hạn mức ngày tối thiểu là 1")
            @Max(value = 10_000_000, message = "Hạn mức ngày tối đa 10.000.000")
            Integer dailyQuota,
            @Size(max = 1000)
            String notes
    ) {
    }

    public record PartnerKeyDto(
            Long id,
            String name,
            String contactEmail,
            Plan plan,
            String keyPrefix,
            int rateLimitPerMinute,
            int dailyQuota,
            boolean active,
            OffsetDateTime revokedAt,
            OffsetDateTime lastUsedAt,
            String notes,
            String createdBy,
            OffsetDateTime createdAt,
            long todayRequests,
            long todayRateLimited,
            long last7DaysRequests,
            long webhookCount
    ) {
    }

    public record CreateKeyResponse(
            PartnerKeyDto key,
            String apiKey
    ) {
    }

    public record UsageDayDto(
            LocalDate date,
            long requestCount,
            long rateLimitedCount
    ) {
    }

    // ---- Quản trị Webhook theo khoá ----

    public record CreateWebhookRequest(
            @NotNull(message = "Chưa chọn trạm quan trắc")
            Long stationId,
            @NotBlank(message = "URL webhook không được để trống")
            @Size(max = 500, message = "URL webhook tối đa 500 ký tự")
            String url,
            @NotNull(message = "Chưa nhập ngưỡng độ mặn")
            @DecimalMin(value = "0.01", message = "Ngưỡng độ mặn phải lớn hơn 0")
            @DecimalMax(value = "40.0", message = "Ngưỡng độ mặn tối đa 40‰")
            Double threshold,
            @DecimalMin(value = "0.0", message = "Cận dưới không âm")
            @DecimalMax(value = "40.0", message = "Cận dưới tối đa 40‰")
            Double minThreshold
    ) {
    }

    public record UpdateWebhookRequest(
            @Size(max = 500, message = "URL webhook tối đa 500 ký tự")
            String url,
            @DecimalMin(value = "0.01", message = "Ngưỡng độ mặn phải lớn hơn 0")
            @DecimalMax(value = "40.0", message = "Ngưỡng độ mặn tối đa 40‰")
            Double threshold,
            @DecimalMin(value = "0.0", message = "Cận dưới không âm")
            @DecimalMax(value = "40.0", message = "Cận dưới tối đa 40‰")
            Double minThreshold,
            Boolean active
    ) {
    }

    public record PartnerWebhookDto(
            Long id,
            Long apiKeyId,
            Long stationId,
            String stationCode,
            String stationName,
            String url,
            double threshold,
            Double minThreshold,
            boolean active,
            boolean forecastExceeding,
            LocalDate riskUntil,
            OffsetDateTime lastDeliveredAt,
            Integer lastStatusCode,
            String lastError,
            OffsetDateTime createdAt
    ) {
    }

    public record CreateWebhookResponse(
            PartnerWebhookDto webhook,
            String secret
    ) {
    }

    public record WebhookTestResultDto(
            boolean delivered,
            Integer statusCode,
            String error
    ) {
    }

    // ---- Cấu hình trang Nhà phát triển ----

    public record PlanInfoDto(
            Plan plan,
            String label,
            int defaultRateLimitPerMinute,
            int defaultDailyQuota
    ) {
    }

    public record DeveloperConfigDto(
            boolean rawMeasurementsEnabled,
            int maxExportDays,
            List<PlanInfoDto> plans
    ) {
    }

    // ---- API dữ liệu cho đối tác (/api/partner/v1/**) ----

    public record PartnerStationDto(
            Long id,
            String code,
            String name,
            String province,
            String riverName,
            Double longitude,
            Double latitude,
            String status,
            LocalDate latestDailyDate,
            Double latestDailySalinity,
            String salinityLevel
    ) {
    }

    public record PartnerDailyMeasurementDto(
            Long stationId,
            String stationCode,
            String stationName,
            LocalDate date,
            String metricType,
            String unit,
            Double avgValue,
            Double minValue,
            Double maxValue,
            long sampleCount
    ) {
    }

    public record PartnerRawMeasurementDto(
            Long id,
            Long stationId,
            String stationCode,
            String stationName,
            String metricType,
            Double value,
            String unit,
            OffsetDateTime recordedAt,
            String qualityStatus
    ) {
    }

    public record PartnerForecastPointDto(
            LocalDate forecastDate,
            Double predictedSalinity,
            Double lowerBound,
            Double upperBound,
            Double confidenceLevel,
            Double riskSalinity,
            String modelVersion,
            OffsetDateTime runAt
    ) {
    }

    public record PartnerStationForecastDto(
            Long stationId,
            String stationCode,
            String stationName,
            String province,
            String modelVersion,
            OffsetDateTime runAt,
            LocalDate dataUntil,
            List<PartnerForecastPointDto> forecasts
    ) {
    }
}

