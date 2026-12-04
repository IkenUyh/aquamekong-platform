package com.aquamekong.entity.field;

import com.aquamekong.entity.crop.Fertilizer;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Một đợt bón phân người dùng nhập cho ruộng của mình (V22). */
@Entity
@Table(name = "field_fertilizer_schedules")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FieldFertilizerSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "field_id", nullable = false)
    private FieldProfile field;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fertilizer_id", nullable = false)
    private Fertilizer fertilizer;

    @Column(name = "planned_on", nullable = false)
    private LocalDate plannedOn;

    @Column(name = "amount_kg", nullable = false)
    private Double amountKg;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }
    }
}
