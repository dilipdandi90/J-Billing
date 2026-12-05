package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Stock history line: opening, added, sold on a bill, returned (bill edited/deleted) or removed. */
@Entity
@Table(name = "stock_movements", indexes = @Index(columnList = "stock_item_id"))
@Getter
@Setter
public class StockMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "stock_item_id")
    private StockItem stockItem;

    private String type;    // OPENING, ADD, SALE, RETURN, REMOVE
    private Integer pieces = 0;                         // signed change
    @Column(precision = 12, scale = 3)
    private BigDecimal weight = BigDecimal.ZERO;        // signed change
    private Integer balancePieces = 0;
    @Column(precision = 12, scale = 3)
    private BigDecimal balanceWeight = BigDecimal.ZERO;

    private Long invoiceId;
    private String reference;                           // invoice number
    @Column(length = 500)
    private String note;

    private LocalDateTime createdAt = LocalDateTime.now();
}
