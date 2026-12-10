package com.aquamekong.entity.crop;

import jakarta.persistence.*;
import lombok.*;

/** Nhu cầu dinh dưỡng theo giai đoạn cây (V22), nối với {@link CropStage}. */
@Entity
@Table(name = "crop_stage_nutrients")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CropStageNutrient {

    @Id
    @Column(name = "crop_stage_id")
    private Long cropStageId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "crop_stage_id")
    private CropStage cropStage;

    @Column(name = "n_min_kg_ha")
    private Double nMinKgHa;

    @Column(name = "n_max_kg_ha")
    private Double nMaxKgHa;

    @Column(name = "p2o5_min_kg_ha")
    private Double p2o5MinKgHa;

    @Column(name = "p2o5_max_kg_ha")
    private Double p2o5MaxKgHa;

    @Column(name = "k2o_min_kg_ha")
    private Double k2oMinKgHa;

    @Column(name = "k2o_max_kg_ha")
    private Double k2oMaxKgHa;

    @Column(name = "n_share_pct")
    private Double nSharePct;

    @Column(name = "p2o5_share_pct")
    private Double p2o5SharePct;

    @Column(name = "k2o_share_pct")
    private Double k2oSharePct;

    @Column(name = "chloride_sensitive", nullable = false)
    private boolean chlorideSensitive;

    @Column(name = "chloride_source", columnDefinition = "TEXT")
    private String chlorideSource;

    @Column(columnDefinition = "TEXT")
    private String source;

    @Column(columnDefinition = "TEXT")
    private String note;
}
