package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "invoice_items")
@Getter
@Setter
public class InvoiceItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id")
    private Invoice invoice;

    private String description;
    private String metal;   // GOLD, SILVER, PLATINUM, OTHER
    private String purity;  // 24K, 22K, 18K, 14K, 999, 925 ...
    private String hsn;
    private String huid;
    private Integer pieces = 1;

    @Column(precision = 12, scale = 3)
    private BigDecimal grossWeight = BigDecimal.ZERO;
    @Column(precision = 12, scale = 3)
    private BigDecimal stoneWeight = BigDecimal.ZERO;
    @Column(precision = 12, scale = 3)
    private BigDecimal netWeight = BigDecimal.ZERO;

    private BigDecimal rate = BigDecimal.ZERO;          // per gram
    private BigDecimal metalValue = BigDecimal.ZERO;
    private String makingType;                          // PER_GRAM, PERCENT, FIXED
    private BigDecimal makingValue = BigDecimal.ZERO;
    private BigDecimal makingAmount = BigDecimal.ZERO;
    private BigDecimal stoneCharges = BigDecimal.ZERO;
    private BigDecimal hallmarkCharges = BigDecimal.ZERO;
    private BigDecimal amount = BigDecimal.ZERO;

    /** Stock line this item was sold from (stock is reduced on save, restored on edit/delete). */
    private Long stockItemId;

    /** Individual serialized stock unit sold on this line (e.g. RNG-0042). */
    private Long stockUnitId;

    @Column(length = 40)
    private String serialNumber;
}
