package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Old gold / silver taken from the customer in exchange. */
@Entity
@Table(name = "exchange_items")
@Getter
@Setter
public class ExchangeItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id")
    private Invoice invoice;

    private String description;
    private String metal;
    private String purity;
    @Column(precision = 12, scale = 3)
    private BigDecimal weight = BigDecimal.ZERO;
    private BigDecimal deductionPercent = BigDecimal.ZERO; // melting / wastage deduction
    private BigDecimal rate = BigDecimal.ZERO;
    @Column(name = "item_value")
    private BigDecimal value = BigDecimal.ZERO;
}
