package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "invoices", indexes = @Index(columnList = "user_id"))
@Getter
@Setter
public class Invoice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    private String invoiceNumber;
    private LocalDate invoiceDate;

    /** Secret random token used for the public "share bill" link (no login needed). */
    @Column(unique = true, length = 40)
    private String shareToken;

    // Customer snapshot (kept even if the customer record changes later)
    private Long customerId;
    private String customerName;
    private String customerMobile;
    private String customerAddress;
    private String customerGstin;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<InvoiceItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<ExchangeItem> exchangeItems = new ArrayList<>();

    // ---- Totals ----
    private BigDecimal metalTotal = BigDecimal.ZERO;
    private BigDecimal makingTotal = BigDecimal.ZERO;
    private BigDecimal otherCharges = BigDecimal.ZERO; // stone + hallmark
    private BigDecimal subTotal = BigDecimal.ZERO;
    private BigDecimal discount = BigDecimal.ZERO;
    private BigDecimal taxableAmount = BigDecimal.ZERO;
    private String gstType; // CGST_SGST, IGST, NONE
    private BigDecimal gstPercent = BigDecimal.ZERO;
    private BigDecimal cgst = BigDecimal.ZERO;
    private BigDecimal sgst = BigDecimal.ZERO;
    private BigDecimal igst = BigDecimal.ZERO;
    private BigDecimal totalWithTax = BigDecimal.ZERO;
    private BigDecimal exchangeTotal = BigDecimal.ZERO;
    private BigDecimal roundOff = BigDecimal.ZERO;
    private BigDecimal grandTotal = BigDecimal.ZERO;

    // ---- Payment ----
    private String paymentMode; // CASH, UPI, CARD, BANK, MIXED
    private BigDecimal amountPaid = BigDecimal.ZERO;
    private BigDecimal balanceDue = BigDecimal.ZERO;
    private String status; // PAID, PARTIAL, UNPAID

    @Column(length = 1000)
    private String notes;

    /** Owner / shop signature for this bill (PNG data URL). */
    @Column(length = 2_000_000)
    private String ownerSignature;
    private LocalDateTime ownerSignedAt;

    /** Customer signature captured on the phone (PNG data URL). */
    @Column(length = 2_000_000)
    private String customerSignature;
    private LocalDateTime signedAt;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();
}
