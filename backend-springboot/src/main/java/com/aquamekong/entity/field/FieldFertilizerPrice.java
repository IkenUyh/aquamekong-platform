package com.aquamekong.entity.field;

import com.aquamekong.entity.crop.Fertilizer;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/** Giá phân bón người dùng tự sửa theo từng ruộng (V22), ưu tiên hơn giá mặc định trong {@link Fertilizer}. */
@Entity
@Table(name = "field_fertilizer_prices")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FieldFertilizerPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "field_id", nullable = false)
    private FieldProfile field;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fertilizer_id", nullable = false)
    private Fertilizer fertilizer;

    @Column(name = "price_vnd_kg", nullable = false)
    private Double priceVndKg;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        updatedAt = OffsetDateTime.now();
    }
}
