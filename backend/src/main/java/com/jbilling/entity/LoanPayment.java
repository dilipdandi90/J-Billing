package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Money received on a loan (PAYMENT / CLOSE) or extra money given (TOPUP). */
@Entity
@Table(name = "loan_payments")
@Getter
@Setter
public class LoanPayment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_id")
    private GoldLoan loan;

    private String type = "PAYMENT";    // PAYMENT, TOPUP, CLOSE
    private LocalDate paymentDate;
    private BigDecimal amount = BigDecimal.ZERO;
    private BigDecimal interestPart = BigDecimal.ZERO;
    private BigDecimal principalPart = BigDecimal.ZERO;
    /** What a PAYMENT is for: null/AUTO = interest first then loan, INTEREST = interest only, PRINCIPAL = reduce the loan amount. */
    private String applyTo;
    private String mode = "CASH";
    @Column(length = 500)
    private String note;

    private LocalDateTime createdAt = LocalDateTime.now();
}
