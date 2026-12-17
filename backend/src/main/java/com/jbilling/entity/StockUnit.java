package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One individually serial-numbered physical piece belonging to a StockItem line (e.g. RNG-0001). */
@Entity
@Table(
        name = "stock_units",
        uniqueConstraints = @UniqueConstraint(name = "uk_stock_unit_user_serial", columnNames = {"user_id", "serial_number"}),
        indexes = {
                @Index(name = "idx_stock_unit_item_status", columnList = "stock_item_id,status"),
                @Index(name = "idx_stock_unit_user_status", columnList = "user_id,status"),
                @Index(name = "idx_stock_unit_user_prefix", columnList = "user_id,serial_prefix")
        }
)
@Getter
@Setter
public class StockUnit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "stock_item_id")
    private StockItem stockItem;

    @Column(name = "serial_prefix", length = 16)
    private String serialPrefix;

    @Column(name = "serial_seq")
    private Long serialSeq;

    @Column(name = "serial_number", nullable = false, length = 40)
    private String serialNumber;

    @Column(length = 16)
    private String huid;

    @Column(precision = 12, scale = 3)
    private BigDecimal grossWeight = BigDecimal.ZERO;

    @Column(precision = 12, scale = 3)
    private BigDecimal stoneWeight = BigDecimal.ZERO;

    @Column(precision = 12, scale = 3)
    private BigDecimal netWeight = BigDecimal.ZERO;

    @Column(length = 16)
    private String makingType;
    private BigDecimal makingValue;
    private BigDecimal stoneCharges;

    /** IN_STOCK, SOLD, REMOVED */
    @Column(nullable = false, length = 16)
    private String status = "IN_STOCK";

    private Long invoiceId;
    private String invoiceNumber;
    private String customerName;
    private LocalDateTime soldAt;

    @Column(length = 500)
    private String notes;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();
}
