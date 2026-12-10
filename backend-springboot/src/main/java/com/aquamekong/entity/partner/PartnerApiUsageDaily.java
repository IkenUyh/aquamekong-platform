package com.aquamekong.entity.partner;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Lượt gọi API đối tác tổng hợp theo từng ngày (giờ VN) và từng khoá. */
@Entity
@Table(name = "partner_api_usage_daily",
        uniqueConstraints = @UniqueConstraint(columnNames = {"api_key_id", "usage_date"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PartnerApiUsageDaily {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "api_key_id", nullable = false)
    private PartnerApiKey apiKey;

    @Column(name = "usage_date", nullable = false)
    private LocalDate usageDate;

    @Column(name = "request_count", nullable = false)
    @Builder.Default
    private long requestCount = 0;

    @Column(name = "rate_limited_count", nullable = false)
    @Builder.Default
    private long rateLimitedCount = 0;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        updatedAt = OffsetDateTime.now();
    }
}

