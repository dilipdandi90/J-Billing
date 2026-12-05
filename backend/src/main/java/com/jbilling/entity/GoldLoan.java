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

/** Gold loan (Girvi / Kalam): customer pledges gold or silver and takes money at interest. */
@Entity
@Table(name = "gold_loans", indexes = @Index(columnList = "user_id"))
@Getter
@Setter
public class GoldLoan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    private String loanNumber;

    // ---- Customer ----
    private Long customerId;
    private String customerName;
    private String customerMobile;
    private String customerAddress;
    private String idProofType;     // Aadhaar, PAN, Voter ID, Driving Licence ...
    private String idProofNumber;
    private String nomineeName;

    // ---- Pledged items ----
    @OneToMany(mappedBy = "loan", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<LoanItem> items = new ArrayList<>();
    @Column(precision = 12, scale = 3)
    private BigDecimal totalGrossWeight = BigDecimal.ZERO;
    @Column(precision = 12, scale = 3)
    private BigDecimal totalNetWeight = BigDecimal.ZERO;
    private BigDecimal estimatedValue = BigDecimal.ZERO;

    // ---- Loan terms (all customisable per loan) ----
    private BigDecimal principal = BigDecimal.ZERO;     // amount given at start
    private BigDecimal interestRate = BigDecimal.ZERO;  // percent
    private String ratePeriod = "MONTH";                // MONTH or YEAR
    private String interestType = "SIMPLE";             // SIMPLE, COMPOUND_MONTHLY, COMPOUND_YEARLY
    private String interestBasis = "DAILY";             // DAILY, HALF_MONTH, FULL_MONTH
    private Integer minInterestMonths = 1;
    private BigDecimal processingFee = BigDecimal.ZERO;
    private Integer tenureMonths = 12;
    private LocalDate startDate;
    private LocalDate dueDate;

    // ---- Status ----
    private String status = "ACTIVE";                   // ACTIVE, CLOSED, FORFEITED
    private LocalDate closedDate;
    private BigDecimal closingAmount;
    private BigDecimal waiver = BigDecimal.ZERO;        // interest discount given at closing

    // ---- Reminders ----
    private Integer reminderDays = 7;
    private LocalDateTime lastReminderAt;
    private Integer reminderCount = 0;

    @OneToMany(mappedBy = "loan", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("paymentDate ASC, id ASC")
    private List<LoanPayment> payments = new ArrayList<>();

    @Column(length = 1000)
    private String notes;

    @Column(length = 2_000_000)
    private String customerSignature;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    /** Calculated balance (not stored), filled by LoanService before returning the loan. */
    @Transient
    private Object summary;

    /** Month-by-month interest (filled when one loan is opened, not stored). */
    @Transient
    private Object schedule;
}
