package com.aquamekong.entity.crop;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

/** Bảng phân bón theo hoạt chất, không theo thương hiệu (V22). */
@Entity
@Table(name = "fertilizers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Fertilizer {

    public enum Role { PRIMARY, AMENDMENT }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, unique = true, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "n_pct")
    private Double nPct;

    @Column(name = "p2o5_pct")
    private Double p2o5Pct;

    @Column(name = "k2o_pct")
    private Double k2oPct;

    @Column(name = "ca_pct")
    private Double caPct;

    @Column(name = "nutrient_source", columnDefinition = "TEXT")
    private String nutrientSource;

    @Column(name = "has_chloride", nullable = false)
    private boolean hasChloride;

    @Column(name = "salt_index")
    private Double saltIndex;

    @Column(name = "salt_index_source", columnDefinition = "TEXT")
    private String saltIndexSource;

    @Column(name = "default_price_vnd_kg")
    private Double defaultPriceVndKg;

    @Column(name = "price_source", columnDefinition = "TEXT")
    private String priceSource;

    @Column(name = "price_as_of")
    private LocalDate priceAsOf;

    @Column(columnDefinition = "TEXT")
    private String note;
}
