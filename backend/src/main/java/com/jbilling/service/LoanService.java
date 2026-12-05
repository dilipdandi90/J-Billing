package com.jbilling.service;

import com.jbilling.entity.*;
import com.jbilling.exception.ApiException;
import com.jbilling.repository.CustomerRepository;
import com.jbilling.repository.GoldLoanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** Gold loans (Girvi / Kalam). */
@Service
public class LoanService {

    private static final Set<String> TYPES = Set.of("SIMPLE", "COMPOUND_MONTHLY", "COMPOUND_YEARLY");
    private static final Set<String> BASES = Set.of("DAILY", "HALF_MONTH", "FULL_MONTH");

    private final GoldLoanRepository loans;
    private final CustomerRepository customers;
    private final ShopService shop;

    public LoanService(GoldLoanRepository loans, CustomerRepository customers, ShopService shop) {
        this.loans = loans;
        this.customers = customers;
        this.shop = shop;
    }

    // ------------------------------------------------------------------ DTOs

    public record ItemInput(String description, String metal, String purity, Integer pieces,
                            BigDecimal grossWeight, BigDecimal netWeight, BigDecimal value) {
    }

    public record LoanInput(Long customerId, String customerName, String customerMobile, String customerAddress,
                            String idProofType, String idProofNumber, String nomineeName,
                            List<ItemInput> items, BigDecimal principal, BigDecimal interestRate, String ratePeriod,
                            String interestType, String interestBasis, Integer minInterestMonths,
                            BigDecimal processingFee, Integer tenureMonths, LocalDate startDate, LocalDate dueDate,
                            Integer reminderDays, String notes) {
    }

    public record PaymentInput(String type, BigDecimal amount, LocalDate date, String mode, String note, String applyTo) {
    }

    public record CloseInput(LocalDate date, BigDecimal waiver, String mode, String note) {
    }

    /** Row for the loan list. */
    public record LoanRow(Long id, String loanNumber, String customerName, String customerMobile, String itemsText,
                          BigDecimal totalNetWeight, BigDecimal principal, BigDecimal interestRate, String ratePeriod,
                          LocalDate startDate, LocalDate dueDate, String status, LocalDate closedDate,
                          BigDecimal principalOutstanding, BigDecimal interestDue, BigDecimal totalDue,
                          long daysToDue, boolean overdue, boolean dueSoon, LocalDateTime lastReminderAt) {
    }

    // ------------------------------------------------------------------ queries

    /** filter: ACTIVE (default), DUE_SOON, OVERDUE, CLOSED, ALL. */
    @Transactional(readOnly = true)
    public List<LoanRow> list(Long userId, String filter, String q) {
        String f = filter == null || filter.isBlank() ? "ACTIVE" : filter.toUpperCase();
        String query = q == null ? "" : q.trim().toLowerCase();
        LocalDate today = LocalDate.now();
        List<LoanRow> out = new ArrayList<>();
        for (GoldLoan l : loans.findByUserIdOrderByIdDesc(userId)) {
            if (!query.isEmpty() && !(contains(l.getLoanNumber(), query) || contains(l.getCustomerName(), query)
                    || contains(l.getCustomerMobile(), query))) continue;
            LoanCalculator.Summary s = LoanCalculator.summarize(l, today, true);
            boolean keep = switch (f) {
                case "ALL" -> true;
                case "CLOSED" -> !"ACTIVE".equals(l.getStatus());
                case "OVERDUE" -> s.overdue();
                case "DUE_SOON" -> s.dueSoon() || s.overdue();
                default -> "ACTIVE".equals(l.getStatus());
            };
            if (keep) out.add(row(l, s));
        }
        if (!"ALL".equals(f) && !"CLOSED".equals(f)) {
            out.sort(Comparator.comparing(LoanRow::dueDate, Comparator.nullsLast(Comparator.naturalOrder())));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats(Long userId) {
        LocalDate today = LocalDate.now();
        BigDecimal principal = BigDecimal.ZERO, interest = BigDecimal.ZERO, gold = BigDecimal.ZERO, silver = BigDecimal.ZERO;
        int active = 0, overdue = 0, dueSoon = 0;
        List<LoanRow> upcoming = new ArrayList<>();
        for (GoldLoan l : loans.findByUserIdAndStatusOrderByDueDateAsc(userId, "ACTIVE")) {
            LoanCalculator.Summary s = LoanCalculator.summarize(l, today, false);
            active++;
            principal = principal.add(s.principalOutstanding());
            interest = interest.add(s.interestDue());
            for (LoanItem it : l.getItems()) {
                if ("SILVER".equals(it.getMetal())) silver = silver.add(nz(it.getNetWeight()));
                else gold = gold.add(nz(it.getNetWeight()));
            }
            if (s.overdue()) overdue++;
            else if (s.dueSoon()) dueSoon++;
            if ((s.overdue() || s.dueSoon()) && upcoming.size() < 6) upcoming.add(row(l, LoanCalculator.summarize(l, today, true)));
        }
        Map<String, Object> m = new HashMap<>();
        m.put("active", active);
        m.put("overdue", overdue);
        m.put("dueSoon", dueSoon);
        m.put("principalOutstanding", principal);
        m.put("interestAccrued", interest);
        m.put("totalDue", principal.add(interest));
        m.put("goldWeight", gold);
        m.put("silverWeight", silver);
        m.put("attention", upcoming);
        return m;
    }

    @Transactional(readOnly = true)
    public GoldLoan get(Long userId, Long id) {
        GoldLoan l = find(userId, id);
        l.getItems().size();
        l.getPayments().size();
        l.setSummary(LoanCalculator.summarize(l, LocalDate.now(), true));
        l.setSchedule(LoanCalculator.schedule(l, LocalDate.now()));
        return l;
    }

    /** Amount needed to close the loan on a given date. */
    @Transactional(readOnly = true)
    public LoanCalculator.Summary quote(Long userId, Long id, LocalDate date) {
        GoldLoan l = find(userId, id);
        return LoanCalculator.summarize(l, date == null ? LocalDate.now() : date, true);
    }

    @Transactional(readOnly = true)
    public List<LoanRow> forCustomer(Long userId, String mobile) {
        if (mobile == null || mobile.isBlank()) return List.of();
        LocalDate today = LocalDate.now();
        return loans.findByUserIdOrderByIdDesc(userId).stream()
                .filter(l -> mobile.trim().equals(l.getCustomerMobile()))
                .map(l -> row(l, LoanCalculator.summarize(l, today, true))).toList();
    }

    // ------------------------------------------------------------------ commands

    @Transactional
    public GoldLoan create(Long userId, LoanInput in) {
        BillingSettings s = shop.settings(userId);
        GoldLoan l = new GoldLoan();
        l.setUser(shop.user(userId));
        l.setLoanNumber(nextNumber(userId, s));
        apply(userId, l, in, s);
        loans.save(l);
        return get(userId, l.getId());
    }

    @Transactional
    public GoldLoan update(Long userId, Long id, LoanInput in) {
        GoldLoan l = find(userId, id);
        if (!"ACTIVE".equals(l.getStatus())) throw ApiException.bad("Only active loans can be edited");
        apply(userId, l, in, shop.settings(userId));
        LoanCalculator.allocate(l);
        l.setUpdatedAt(LocalDateTime.now());
        return get(userId, id);
    }

    @Transactional
    public GoldLoan addPayment(Long userId, Long id, PaymentInput in) {
        GoldLoan l = active(userId, id);
        BigDecimal amount = money(nz(in.amount()));
        if (amount.signum() <= 0) throw ApiException.bad("Amount must be greater than zero");
        String type = "TOPUP".equalsIgnoreCase(in.type()) ? "TOPUP" : "PAYMENT";
        LocalDate date = in.date() == null ? LocalDate.now() : in.date();
        if (date.isBefore(l.getStartDate())) throw ApiException.bad("Date is before the loan start date");
        String applyTo = null;
        if ("PAYMENT".equals(type)) {
            LoanCalculator.Summary at = LoanCalculator.summarize(l, date, false);
            BigDecimal due = at.totalDue();
            if (amount.compareTo(due) > 0) {
                throw ApiException.bad("Payment is more than the amount due (" + due + "). Use Close Loan to settle it.");
            }
            if ("INTEREST".equalsIgnoreCase(in.applyTo())) {
                applyTo = "INTEREST";
                if (amount.compareTo(at.interestDue()) > 0) {
                    throw ApiException.bad("Interest pending is only " + at.interestDue() + ". Use Part payment to reduce the loan.");
                }
            } else if ("PRINCIPAL".equalsIgnoreCase(in.applyTo())) {
                applyTo = "PRINCIPAL";
                if (amount.compareTo(at.principalOutstanding()) >= 0) {
                    throw ApiException.bad("Part payment must be less than the loan amount (" + at.principalOutstanding() + "). Use Close Loan to settle it.");
                }
            }
        }
        LoanPayment p = new LoanPayment();
        p.setLoan(l);
        p.setType(type);
        p.setAmount(amount);
        p.setPaymentDate(date);
        p.setMode(blankTo(in.mode(), "CASH"));
        p.setNote(in.note());
        p.setApplyTo(applyTo);
        l.getPayments().add(p);
        LoanCalculator.allocate(l);
        l.setUpdatedAt(LocalDateTime.now());
        return get(userId, id);
    }

    @Transactional
    public GoldLoan deletePayment(Long userId, Long id, Long paymentId) {
        GoldLoan l = find(userId, id);
        LoanPayment p = l.getPayments().stream().filter(x -> x.getId().equals(paymentId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Payment"));
        if ("CLOSE".equals(p.getType())) throw ApiException.bad("Use Reopen to undo a closing payment");
        l.getPayments().remove(p);
        LoanCalculator.allocate(l);
        l.setUpdatedAt(LocalDateTime.now());
        return get(userId, id);
    }

    @Transactional
    public GoldLoan close(Long userId, Long id, CloseInput in) {
        GoldLoan l = active(userId, id);
        LocalDate date = in.date() == null ? LocalDate.now() : in.date();
        if (date.isBefore(l.getStartDate())) throw ApiException.bad("Date is before the loan start date");
        LoanCalculator.Summary s = LoanCalculator.summarize(l, date, true);
        BigDecimal waiver = money(nz(in.waiver()).max(BigDecimal.ZERO));
        if (waiver.compareTo(s.totalDue()) > 0) throw ApiException.bad("Discount is more than the amount due");
        BigDecimal pay = money(s.totalDue().subtract(waiver));

        LoanPayment p = new LoanPayment();
        p.setLoan(l);
        p.setType("CLOSE");
        p.setAmount(pay);
        p.setPaymentDate(date);
        p.setMode(blankTo(in.mode(), "CASH"));
        p.setNote(in.note());
        l.getPayments().add(p);
        l.setStatus("CLOSED");
        l.setClosedDate(date);
        l.setClosingAmount(pay);
        l.setWaiver(waiver);
        LoanCalculator.allocate(l);
        l.setUpdatedAt(LocalDateTime.now());
        return get(userId, id);
    }

    @Transactional
    public GoldLoan reopen(Long userId, Long id) {
        GoldLoan l = find(userId, id);
        if ("ACTIVE".equals(l.getStatus())) throw ApiException.bad("Loan is already active");
        l.getPayments().removeIf(p -> "CLOSE".equals(p.getType()));
        l.setStatus("ACTIVE");
        l.setClosedDate(null);
        l.setClosingAmount(null);
        l.setWaiver(BigDecimal.ZERO);
        LoanCalculator.allocate(l);
        l.setUpdatedAt(LocalDateTime.now());
        return get(userId, id);
    }

    /** Ornaments kept / sold by the shop because the loan was not repaid. */
    @Transactional
    public GoldLoan forfeit(Long userId, Long id, String note) {
        GoldLoan l = active(userId, id);
        l.setStatus("FORFEITED");
        l.setClosedDate(LocalDate.now());
        if (note != null && !note.isBlank()) {
            l.setNotes(((l.getNotes() == null ? "" : l.getNotes() + "\n") + "Forfeited: " + note.trim()));
        }
        l.setUpdatedAt(LocalDateTime.now());
        return get(userId, id);
    }

    @Transactional
    public GoldLoan markReminded(Long userId, Long id) {
        GoldLoan l = find(userId, id);
        l.setLastReminderAt(LocalDateTime.now());
        l.setReminderCount((l.getReminderCount() == null ? 0 : l.getReminderCount()) + 1);
        return get(userId, id);
    }

    @Transactional
    public GoldLoan setSignature(Long userId, Long id, String signature) {
        GoldLoan l = find(userId, id);
        l.setCustomerSignature(signature == null || signature.isBlank() ? null : signature);
        return get(userId, id);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        loans.delete(find(userId, id));
    }

    // ------------------------------------------------------------------ helpers

    private void apply(Long userId, GoldLoan l, LoanInput in, BillingSettings s) {
        if (in.customerName() == null || in.customerName().isBlank()) throw ApiException.bad("Enter the customer name");
        if (in.items() == null || in.items().isEmpty()) throw ApiException.bad("Add at least one pledged item");
        BigDecimal principal = money(nz(in.principal()));
        if (principal.signum() <= 0) throw ApiException.bad("Enter the loan amount");

        l.setCustomerName(in.customerName().trim());
        l.setCustomerMobile(trim(in.customerMobile()));
        l.setCustomerAddress(trim(in.customerAddress()));
        l.setIdProofType(trim(in.idProofType()));
        l.setIdProofNumber(in.idProofNumber() == null ? null : in.idProofNumber().trim().toUpperCase());
        l.setNomineeName(trim(in.nomineeName()));
        l.setCustomerId(linkCustomer(userId, in));

        l.getItems().clear();
        BigDecimal gross = BigDecimal.ZERO, net = BigDecimal.ZERO, value = BigDecimal.ZERO;
        for (ItemInput ii : in.items()) {
            LoanItem it = new LoanItem();
            it.setLoan(l);
            it.setDescription(blankTo(ii.description(), "Ornament"));
            it.setMetal("SILVER".equalsIgnoreCase(ii.metal()) ? "SILVER" : "GOLD");
            it.setPurity(trim(ii.purity()));
            it.setPieces(ii.pieces() == null || ii.pieces() < 1 ? 1 : ii.pieces());
            it.setGrossWeight(weight(ii.grossWeight()));
            BigDecimal nw = ii.netWeight() == null || ii.netWeight().signum() <= 0 ? it.getGrossWeight() : weight(ii.netWeight());
            it.setNetWeight(nw);
            it.setValue(money(nz(ii.value())));
            gross = gross.add(it.getGrossWeight());
            net = net.add(nw);
            value = value.add(it.getValue());
            l.getItems().add(it);
        }
        l.setTotalGrossWeight(gross);
        l.setTotalNetWeight(net);
        l.setEstimatedValue(money(value));

        l.setPrincipal(principal);
        l.setInterestRate(in.interestRate() == null ? s.getLoanInterestRate() : in.interestRate().max(BigDecimal.ZERO));
        l.setRatePeriod("YEAR".equalsIgnoreCase(in.ratePeriod()) ? "YEAR"
                : in.ratePeriod() == null ? s.getLoanRatePeriod() : "MONTH");
        l.setInterestType(pick(in.interestType(), TYPES, s.getLoanInterestType()));
        l.setInterestBasis(pick(in.interestBasis(), BASES, s.getLoanInterestBasis()));
        l.setMinInterestMonths(in.minInterestMonths() == null ? s.getLoanMinMonths() : Math.max(0, in.minInterestMonths()));
        l.setProcessingFee(money(nz(in.processingFee()).max(BigDecimal.ZERO)));
        l.setTenureMonths(in.tenureMonths() == null || in.tenureMonths() < 1 ? s.getLoanTenureMonths() : in.tenureMonths());
        l.setStartDate(in.startDate() == null ? LocalDate.now() : in.startDate());
        l.setDueDate(in.dueDate() != null ? in.dueDate() : l.getStartDate().plusMonths(l.getTenureMonths()));
        if (l.getDueDate().isBefore(l.getStartDate())) throw ApiException.bad("Due date is before the start date");
        l.setReminderDays(in.reminderDays() == null ? s.getLoanReminderDays() : Math.max(0, in.reminderDays()));
        l.setNotes(in.notes());
    }

    /** Find or create the customer by mobile so loans appear with the customer's bills. */
    private Long linkCustomer(Long userId, LoanInput in) {
        Customer c = null;
        if (in.customerId() != null) c = customers.findByIdAndUserId(in.customerId(), userId).orElse(null);
        String mobile = trim(in.customerMobile());
        if (c == null && mobile != null) c = customers.findFirstByUserIdAndMobile(userId, mobile).orElse(null);
        if (c == null && mobile != null) {
            c = new Customer();
            c.setUser(shop.user(userId));
            c.setName(in.customerName().trim());
            c.setMobile(mobile);
        }
        if (c == null) return null;
        if (c.getAddress() == null && in.customerAddress() != null && !in.customerAddress().isBlank()) {
            c.setAddress(in.customerAddress().trim());
        }
        customers.save(c);
        return c.getId();
    }

    private LoanRow row(GoldLoan l, LoanCalculator.Summary s) {
        String items = l.getItems().stream().map(LoanItem::getDescription).distinct().limit(3)
                .reduce((a, b) -> a + ", " + b).orElse("");
        return new LoanRow(l.getId(), l.getLoanNumber(), l.getCustomerName(), l.getCustomerMobile(), items,
                l.getTotalNetWeight(), l.getPrincipal(), l.getInterestRate(), l.getRatePeriod(),
                l.getStartDate(), l.getDueDate(), l.getStatus(), l.getClosedDate(),
                s.principalOutstanding(), s.interestDue(), s.totalDue(), s.daysToDue(), s.overdue(), s.dueSoon(),
                l.getLastReminderAt());
    }

    private GoldLoan find(Long userId, Long id) {
        return loans.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Loan"));
    }

    private GoldLoan active(Long userId, Long id) {
        GoldLoan l = find(userId, id);
        if (!"ACTIVE".equals(l.getStatus())) throw ApiException.bad("This loan is already " + l.getStatus().toLowerCase());
        return l;
    }

    private String nextNumber(Long userId, BillingSettings s) {
        long n = s.getNextLoanNumber() == null || s.getNextLoanNumber() < 1 ? 1 : s.getNextLoanNumber();
        String prefix = s.getLoanPrefix() == null ? "" : s.getLoanPrefix();
        String number;
        do {
            number = prefix + String.format("%04d", n++);
        } while (loans.existsByUserIdAndLoanNumber(userId, number));
        s.setNextLoanNumber(n);
        return number;
    }

    private static boolean contains(String v, String q) {
        return v != null && v.toLowerCase().contains(q);
    }

    private static String pick(String v, Set<String> allowed, String def) {
        return v != null && allowed.contains(v.toUpperCase()) ? v.toUpperCase() : def;
    }

    private static String trim(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String blankTo(String v, String def) {
        return v == null || v.isBlank() ? def : v.trim();
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal weight(BigDecimal v) {
        return nz(v).setScale(3, RoundingMode.HALF_UP);
    }
}
