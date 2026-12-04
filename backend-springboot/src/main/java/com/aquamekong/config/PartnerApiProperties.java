package com.aquamekong.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Cấu hình cho Partner API (/api/partner/v1/**), xuất CSV và webhook đối tác.
 * <p>
 * Dữ liệu cảm biến là của RYNAN: khi chưa có văn bản đồng ý của RYNAN, cờ
 * {@link #rawMeasurementsEnabled} mặc định {@code false} — API đối tác chỉ trả
 * dự báo của nhóm và số đo đã lấy trung bình theo ngày. Khi RYNAN đồng ý, chỉ
 * cần bật {@code PARTNER_RAW_MEASUREMENTS_ENABLED=true}.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.partner")
public class PartnerApiProperties {

    /**
     * Cờ mở dữ liệu số đo thô theo giờ của cảm biến RYNAN.
     * Mặc định false cho tới khi có văn bản đồng ý của RYNAN.
     */
    private boolean rawMeasurementsEnabled = false;

    /** Khoảng ngày tối đa cho mỗi truy vấn lịch sử hoặc xuất CSV của đối tác. */
    private int maxExportDays = 90;

    /** Chu kỳ (ms) ghi gộp lượt dùng từ bộ nhớ vào DB. */
    private long usageFlushIntervalMs = 30_000L;

    private Webhook webhook = new Webhook();

    @Getter
    @Setter
    public static class Webhook {
        private int connectTimeoutMs = 5_000;
        private int readTimeoutMs = 10_000;
        private int maxAttempts = 3;
        private long retryBackoffMs = 1_000L;
        private int maxWebhooksPerKey = 20;
    }

    public static PartnerApiProperties defaults() {
        return new PartnerApiProperties();
    }
}

