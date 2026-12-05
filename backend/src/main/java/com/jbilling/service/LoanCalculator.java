package com.jbilling.service;

import com.jbilling.entity.GoldLoan;
import com.jbilling.entity.LoanPayment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Gold loan interest maths.
 * <p>
 * Walks through the loan from the start date. At every payment or top-up the interest so far is worked out on
 * the principal then outstanding; payments clear interest first, then principal. Settings per loan:
 * <ul>
 *   <li>rate per MONTH or per YEAR</li>
 *   <li>SIMPLE, COMPOUND_MONTHLY (interest on interest every month), COMPOUND_YEARLY</li>
 *   <li>DAILY (exact days), HALF_MONTH (part month counts as ½ up to 15 days, else 1), FULL_MONTH (any part month = 1)</li>
 *   <li>minimum interest months when closing early</li>
 * </ul>
 */
public final class LoanCalculator {
    private LoanCalculator() {
    }

    public record Summary(
            LocalDate asOf,
            BigDecimal principalGiven,       // starting amount + top-ups
            BigDecimal principalOutstanding,
            BigDecimal interestDue,
            BigDecimal totalDue,
            BigDecimal totalInterest,        // interest charged so far (paid + unpaid)
            BigDecimal interestPaid,
            BigDecimal principalPaid,
            BigDecimal totalPaid,
            BigDecimal monthlyInterest,      // interest for one month on today's principal
            BigDecimal monthlyRate,          // percent per month
            long daysElapsed,
            BigDecimal monthsCharged,
            long daysToDue,                  // negative = overdue by that many days
            boolean overdue,
            boolean dueSoon,
            BigDecimal ltvPercent) {         // principal outstanding / pledged value
    }

    /** Payment split worked out while walking the timeline. */
    public record Split(BigDecimal interestPart, BigDecimal principalPart) {
    }

    public static Summary summarize(GoldLoan loan, LocalDate asOf, boolean applyMinimum) {
        return walk(loan, asOf, applyMinimum, null);
    }

    /** Recalculate interest/principal split of every payment (stored on the payment rows). */
    public static void allocate(GoldLoan loan) {
        walk(loan, LocalDate.now().plusYears(100), false, new ArrayList<>());
    }

    private static Summary walk(GoldLoan loan, LocalDate asOf, boolean applyMinimum, List<Split> splits) {
        LocalDate start = loan.getStartDate() == null ? LocalDate.now() : loan.getStartDate();
        if ("CLOSED".equals(loan.getStatus()) && loan.getClosedDate() != null && asOf.isAfter(loan.getClosedDate())) {
            asOf = loan.getClosedDate();
        }
        double r = monthlyRate(loan);

        double p = nz(loan.getPrincipal());
        double given = p, i = 0, charged = 0, intPaid = 0, prinPaid = 0, paid = 0;
        LocalDate d = start;

        List<LoanPayment> events = new ArrayList<>(loan.getPayments());
        events.sort(Comparator.comparing(LoanPayment::getPaymentDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(x -> x.getId() == null ? Long.MAX_VALUE : x.getId()));

        for (LoanPayment e : events) {
            LocalDate t = e.getPaymentDate() == null ? start : e.getPaymentDate();
            if (t.isAfter(asOf)) break;
            if (t.isBefore(d)) t = d;
            double add = interest(loan, p, i, d, t, r);
            i += add;
            charged += add;
            d = t;
            double amt = nz(e.getAmount());
            if ("TOPUP".equals(e.getType())) {
                p += amt;
                given += amt;
                if (splits != null) setSplit(e, 0, 0);
                continue;
            }
            if ("CLOSE".equals(e.getType()) && applyMinimumAtClose(loan, start, t)) {
                // minimum interest period also applies on the closing day
                LocalDate minEnd = start.plusMonths(nzi(loan.getMinInterestMonths()));
                double extra = Math.max(0, interestFor(loan, p, start, minEnd, r) - charged);
                i += extra;
                charged += extra;
            }
            double ip, pp;
            if ("PRINCIPAL".equals(e.getApplyTo())) {
                // part payment: reduces the loan amount; pending interest stays due
                pp = Math.min(amt, p);
                ip = Math.min(amt - pp, i);
            } else {
                ip = Math.min(amt, i);
                pp = Math.min(amt - ip, p);
            }
            if ("CLOSE".equals(e.getType())) {
                // waiver given at closing reduces what was owed; whatever is left is treated as paid off
                ip = Math.min(i, amt);
                pp = Math.max(0, amt - ip);
                double waived = Math.max(0, (i - ip) + (p - pp));
                i = 0;
                p = 0;
                charged -= waived;
            } else {
                i -= ip;
                p -= pp;
            }
            intPaid += ip;
            prinPaid += pp;
            paid += amt;
            if (splits != null) setSplit(e, ip, pp);
        }

        if (!"CLOSED".equals(loan.getStatus())) {
            LocalDate end = asOf;
            if (applyMinimum) {
                LocalDate minEnd = start.plusMonths(nzi(loan.getMinInterestMonths()));
                if (minEnd.isAfter(end)) end = minEnd;
            }
            if (end.isAfter(d)) {
                double add = interest(loan, p, i, d, end, r);
                i += add;
                charged += add;
            }
        }

        LocalDate due = loan.getDueDate();
        long daysToDue = due == null ? 0 : ChronoUnit.DAYS.between(asOf, due);
        boolean active = "ACTIVE".equals(loan.getStatus());
        int remind = loan.getReminderDays() == null ? 7 : loan.getReminderDays();
        double value = nz(loan.getEstimatedValue());

        return new Summary(
                asOf,
                money(given), money(p), money(i), money(p + i),
                money(charged), money(intPaid), money(prinPaid), money(paid),
                money(p * r / 100), BigDecimal.valueOf(r).setScale(4, RoundingMode.HALF_UP),
                Math.max(0, ChronoUnit.DAYS.between(start, asOf)),
                BigDecimal.valueOf(months(loan, start, asOf)).setScale(2, RoundingMode.HALF_UP),
                daysToDue,
                active && due != null && daysToDue < 0,
                active && due != null && daysToDue >= 0 && daysToDue <= remind,
                value > 0 ? BigDecimal.valueOf(p * 100 / value).setScale(1, RoundingMode.HALF_UP) : BigDecimal.ZERO);
    }

    /** One month of the loan in the month-by-month interest table. */
    public record Month(int no, LocalDate from, LocalDate to, BigDecimal principal, BigDecimal interest,
                        BigDecimal paid, BigDecimal pending, String status) {   // PAID, PART, DUE, RUNNING
    }

    /**
     * Interest month by month from the start date up to the running month (or the closing date).
     * Interest received so far is matched to the oldest months first.
     */
    public static List<Month> schedule(GoldLoan loan, LocalDate today) {
        LocalDate start = loan.getStartDate() == null ? today : loan.getStartDate();
        boolean closed = !"ACTIVE".equals(loan.getStatus()) && loan.getClosedDate() != null;
        LocalDate last = closed ? loan.getClosedDate() : today;
        double interestPaid = nz(summarize(loan, today, false).interestPaid());
        List<Month> out = new ArrayList<>();
        double before = 0;
        for (int k = 0; k < 240; k++) {
            LocalDate from = start.plusMonths(k);
            if (k > 0 && !from.isBefore(last) && (closed || from.isAfter(last))) break;
            LocalDate to = start.plusMonths(k + 1);
            if (closed && to.isAfter(last)) to = last;
            if (!to.isAfter(from)) break;
            double cum = nz(summarize(loan, to, false).totalInterest());
            double inMonth = Math.max(0, cum - before);
            before = cum;
            double paidHere = Math.min(interestPaid, inMonth);
            interestPaid -= paidHere;
            double pending = inMonth - paidHere;
            String status = pending < 0.5 ? "PAID" : to.isAfter(today) ? "RUNNING" : paidHere >= 0.5 ? "PART" : "DUE";
            out.add(new Month(k + 1, from, to, summarize(loan, from, false).principalOutstanding(),
                    money(inMonth), money(paidHere), money(Math.max(0, pending)), status));
        }
        return out;
    }

    private static boolean applyMinimumAtClose(GoldLoan loan, LocalDate start, LocalDate closeDate) {
        return nzi(loan.getMinInterestMonths()) > 0 && start.plusMonths(nzi(loan.getMinInterestMonths())).isAfter(closeDate);
    }

    private static void setSplit(LoanPayment e, double ip, double pp) {
        e.setInterestPart(money(ip));
        e.setPrincipalPart(money(pp));
    }

    /** Interest for one stretch of time on principal p (and unpaid interest i when compounding). */
    private static double interest(GoldLoan loan, double p, double i, LocalDate from, LocalDate to, double r) {
        if (!to.isAfter(from) || r <= 0) return 0;
        double m = months(loan, from, to);
        String type = loan.getInterestType() == null ? "SIMPLE" : loan.getInterestType();
        double rr = r / 100;
        return switch (type) {
            case "COMPOUND_MONTHLY" -> {
                double whole = Math.floor(m);
                double factor = Math.pow(1 + rr, whole) * (1 + rr * (m - whole));
                yield (p + i) * (factor - 1);
            }
            case "COMPOUND_YEARLY" -> {
                double years = Math.floor(m / 12);
                double factor = Math.pow(1 + rr * 12, years) * (1 + rr * (m - years * 12));
                yield (p + i) * (factor - 1);
            }
            default -> p * rr * m;
        };
    }

    private static double interestFor(GoldLoan loan, double p, LocalDate from, LocalDate to, double r) {
        return interest(loan, p, 0, from, to, r);
    }

    /** Months to charge between two dates according to the loan's basis. */
    public static double months(GoldLoan loan, LocalDate from, LocalDate to) {
        if (!to.isAfter(from)) return 0;
        String basis = loan.getInterestBasis() == null ? "DAILY" : loan.getInterestBasis();
        if ("DAILY".equals(basis)) {
            return ChronoUnit.DAYS.between(from, to) * 12.0 / 365.0;
        }
        long whole = ChronoUnit.MONTHS.between(from, to);
        long left = ChronoUnit.DAYS.between(from.plusMonths(whole), to);
        if (left == 0) return whole;
        if ("HALF_MONTH".equals(basis)) return whole + (left <= 15 ? 0.5 : 1);
        return whole + 1;
    }

    public static double monthlyRate(GoldLoan loan) {
        double rate = nz(loan.getInterestRate());
        return "YEAR".equals(loan.getRatePeriod()) ? rate / 12 : rate;
    }

    private static double nz(BigDecimal v) {
        return v == null ? 0 : v.doubleValue();
    }

    private static int nzi(Integer v) {
        return v == null ? 0 : v;
    }

    private static BigDecimal money(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }
}
