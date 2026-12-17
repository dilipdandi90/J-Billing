package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One stock line of the shop, e.g. "22K Ladies Ring" – 6 pcs, 31.400 g. Name is typed freely by the owner. */
@Entity
@Table(name = "stock_items", indexes = @Index(columnList = "user_id"))
@Getter
@Setter
public class StockItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false)
    private String name;
    private String metal;   // GOLD or SILVER
    private String purity;  // 24K, 22K, 999, 925 ...
    private String huid;
    @Column(length = 16)
    private String serialPrefix;

    private Integer pieces = 0;
    private Integer soldPieces = 0;
    @Column(precision = 12, scale = 3)
    private BigDecimal weight = BigDecimal.ZERO;        // grams in stock (gross)

    /** Warn when weight in stock falls to or below this (0 = no alert). */
    @Column(precision = 12, scale = 3)
    private BigDecimal lowStockWeight = BigDecimal.ZERO;

    /** Optional tag making charge & stone charge copied into bills when picked. */
    @Column(length = 16)
    private String makingType;   // PERCENT, PER_GRAM, FIXED (null = shop default)
    private BigDecimal makingValue;
    private BigDecimal stoneCharges;

    @Column(length = 500)
    private String notes;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    public boolean isLowStock() {
        return lowStockWeight != null && lowStockWeight.signum() > 0 && weight != null && weight.compareTo(lowStockWeight) <= 0;
    }
}
