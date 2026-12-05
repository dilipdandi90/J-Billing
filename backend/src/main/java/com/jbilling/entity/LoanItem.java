package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "loan_items")
@Getter
@Setter
public class LoanItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_id")
    private GoldLoan loan;

    private String description;
    private String metal;   // GOLD or SILVER
    private String purity;
    private Integer pieces = 1;
    @Column(precision = 12, scale = 3)
    private BigDecimal grossWeight = BigDecimal.ZERO;
    @Column(precision = 12, scale = 3)
    private BigDecimal netWeight = BigDecimal.ZERO;
    @Column(name = "item_value") // "value" is a reserved word in H2
    private BigDecimal value = BigDecimal.ZERO;
}
