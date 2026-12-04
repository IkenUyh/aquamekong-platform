package com.aquamekong.entity.partner;

import com.aquamekong.entity.station.Station;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Webhook đối tác gắn theo khoá API và trạm quan trắc.
 * Chạy cùng lượt {@code StationWatchJob}, chỉ gửi POST khi trạng thái vượt ngưỡng đổi.
 */
@Entity
@Table(name = "partner_webhooks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PartnerWebhook {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "api_key_id", nullable = false)
    private PartnerApiKey apiKey;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "station_id", nullable = false)
    private Station station;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(nullable = false, length = 128)
    private String secret;

    @Column(nullable = false)
    private double threshold;

    @Column(name = "min_threshold")
    private Double minThreshold;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "forecast_exceeding", nullable = false)
    @Builder.Default
    private boolean forecastExceeding = false;

    @Column(name = "risk_until")
    private LocalDate riskUntil;

    @Column(name = "last_delivered_at")
    private OffsetDateTime lastDeliveredAt;

    @Column(name = "last_status_code")
    private Integer lastStatusCode;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}

