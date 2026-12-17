package com.jbilling.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Per-shop billing configuration: rates, GST, making charges, template, numbering. */
@Entity
@Table(name = "billing_settings")
@Getter
@Setter
public class BillingSettings {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @OneToOne(optional = false)
    @JoinColumn(name = "user_id", unique = true)
    private User user;

    // ---- Today's metal rates (per gram) ----
    private BigDecimal gold24Rate = new BigDecimal("12800");
    private BigDecimal gold22Rate = new BigDecimal("11725");
    private BigDecimal gold18Rate = new BigDecimal("9600");
    private BigDecimal gold14Rate = new BigDecimal("7488");
    private BigDecimal silverRate = new BigDecimal("150");
    private BigDecimal platinumRate = new BigDecimal("3200");
    private LocalDateTime ratesUpdatedAt;
    /** Automatically update shop rates from live market gold rate on schedule. */
    private Boolean autoSyncRates = true;
    /** Shop billing rate update interval in minutes (default 60 = 1 hour). */
    private Integer rateUpdateIntervalMinutes = 60;
    /** Default India domestic market adjustment (%) over international USD spot (duty + local bullion spread). */
    private BigDecimal marketPremiumPercent = new BigDecimal("17");

    // ---- Tax ----
    private boolean gstEnabled = true;
    /** Total GST % applied on the bill (e.g. 3 = 1.5% CGST + 1.5% SGST). */
    private BigDecimal gstPercent = new BigDecimal("3");
    /** CGST_SGST (intra-state) or IGST (inter-state). */
    private String defaultGstType = "CGST_SGST";
    private String goldHsn = "7113";
    private String silverHsn = "7113";

    // ---- Making charges defaults ----
    /** PER_GRAM, PERCENT or FIXED */
    private String defaultMakingType = "PERCENT";
    private BigDecimal defaultGoldMaking = new BigDecimal("12");
    private BigDecimal defaultSilverMaking = new BigDecimal("10");
    private BigDecimal defaultHallmarkCharge = new BigDecimal("45");

    // ---- Item catalogue (comma separated, owner can add their own) ----
    @Column(length = 2000)
    private String itemTypes = "Ring,Chain,Necklace,Bangle,Earrings,Pendant,Bracelet,Mangalsutra,Anklet,Nose Pin,Coin,Bar";

    /** Silver purities offered on bills (comma separated, owner can add custom ones like 950, 830). */
    @Column(length = 500)
    private String silverPurities = "999,925,800";

    // ---- Invoice ----
    private String invoicePrefix = "INV-";
    private Long nextInvoiceNumber = 1L;
    private boolean roundOff = true;
    /** royal, classic, modern, minimal, thermal (80 mm slip) */
    private String template = "royal";
    private String accentColor = "#b8860b";
    private String currencySymbol = "₹";
    private boolean showHuid = true;
    private boolean showBankDetails = true;
    private boolean showSignature = true;
    @Column(columnDefinition = "boolean default true")
    private boolean showCustomerSignature = true;
    private boolean showAmountInWords = true;
    private boolean enableOldGoldExchange = true;
    private String invoiceTitle = "TAX INVOICE";

    @Column(length = 2000)
    private String termsAndConditions = "1. Goods once sold will not be taken back.\n"
            + "2. Making charges and GST are non-refundable on exchange.\n"
            + "3. All weights are verified in front of the customer.\n"
            + "4. Subject to local jurisdiction.";

    private String footerNote = "Thank you for shopping with us! Visit again.";

    // ---- Gold loan (Girvi / Kalam) defaults: copied into each new loan, editable per loan ----
    private String loanPrefix = "GL-";
    private Long nextLoanNumber = 1L;
    private BigDecimal loanInterestRate = new BigDecimal("2");
    /** MONTH or YEAR */
    private String loanRatePeriod = "MONTH";
    /** SIMPLE, COMPOUND_MONTHLY, COMPOUND_YEARLY */
    private String loanInterestType = "SIMPLE";
    /** DAILY (exact days), HALF_MONTH (part month = half / full), FULL_MONTH (part month = full month) */
    private String loanInterestBasis = "DAILY";
    private Integer loanMinMonths = 1;
    private Integer loanTenureMonths = 12;
    /** Max loan as % of gold value (shown as a guide when creating a loan). */
    private BigDecimal loanLtvPercent = new BigDecimal("75");
    /** Remind this many days before the due date. */
    private Integer loanReminderDays = 7;

    @Column(length = 2000)
    private String loanTerms = "1. Interest is charged monthly at the agreed rate until the loan is closed.\n"
            + "2. Pledged ornaments are returned only on full payment of principal and interest.\n"
            + "3. If the loan is not renewed or closed by the due date, the shop may sell the pledged ornaments after notice.\n"
            + "4. Bring this receipt and ID proof when closing the loan.";
}
