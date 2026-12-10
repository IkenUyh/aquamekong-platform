package com.aquamekong.entity.partner;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/**
 * Khoá API chỉ đọc cấp cho doanh nghiệp / dự án đối tác.
 * Chỉ lưu tiền tố ({@code keyPrefix}) và bản băm SHA-256 ({@code keyHash});
 * khoá thô chỉ trả về một lần khi quản trị viên tạo.
 */
@Entity
@Table(name = "partner_api_keys")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PartnerApiKey {

    public enum Plan {
        FREE(30, 1_000, "Miễn phí"),
        PRO(120, 20_000, "Chuyên nghiệp"),
        ENTERPRISE(600, 200_000, "Doanh nghiệp");

        private final int defaultRateLimitPerMinute;
        private final int defaultDailyQuota;
        private final String label;

        Plan(int defaultRateLimitPerMinute, int defaultDailyQuota, String label) {
            this.defaultRateLimitPerMinute = defaultRateLimitPerMinute;
            this.defaultDailyQuota = defaultDailyQuota;
            this.label = label;
        }

        public int defaultRateLimitPerMinute() {
            return defaultRateLimitPerMinute;
        }

        public int defaultDailyQuota() {
            return defaultDailyQuota;
        }

        public String label() {
            return label;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "contact_email", length = 255)
    private String contactEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Plan plan = Plan.FREE;

    @Column(name = "key_prefix", nullable = false, unique = true, length = 24)
    private String keyPrefix;

    @Column(name = "key_hash", nullable = false, length = 64)
    private String keyHash;

    @Column(name = "rate_limit_per_minute", nullable = false)
    private int rateLimitPerMinute;

    @Column(name = "daily_quota", nullable = false)
    private int dailyQuota;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    @Column(name = "last_used_at")
    private OffsetDateTime lastUsedAt;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_by", length = 100)
    private String createdBy;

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

