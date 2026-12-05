package com.jbilling.controller;

import com.jbilling.config.CurrentUser;
import com.jbilling.entity.GoldLoan;
import com.jbilling.service.LoanCalculator;
import com.jbilling.service.LoanService;
import com.jbilling.service.LoanService.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/loans")
public class LoanController {

    private final LoanService loans;

    public LoanController(LoanService loans) {
        this.loans = loans;
    }

    @GetMapping
    public List<LoanRow> list(@RequestParam(required = false) String filter, @RequestParam(required = false) String q,
                              @RequestParam(required = false) String mobile) {
        if (mobile != null && !mobile.isBlank()) return loans.forCustomer(CurrentUser.id(), mobile);
        return loans.list(CurrentUser.id(), filter, q);
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return loans.stats(CurrentUser.id());
    }

    @GetMapping("/{id}")
    public GoldLoan get(@PathVariable Long id) {
        return loans.get(CurrentUser.id(), id);
    }

    @GetMapping("/{id}/quote")
    public LoanCalculator.Summary quote(@PathVariable Long id,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return loans.quote(CurrentUser.id(), id, date);
    }

    @PostMapping
    public GoldLoan create(@RequestBody LoanInput in) {
        return loans.create(CurrentUser.id(), in);
    }

    @PutMapping("/{id}")
    public GoldLoan update(@PathVariable Long id, @RequestBody LoanInput in) {
        return loans.update(CurrentUser.id(), id, in);
    }

    @PostMapping("/{id}/payments")
    public GoldLoan addPayment(@PathVariable Long id, @RequestBody PaymentInput in) {
        return loans.addPayment(CurrentUser.id(), id, in);
    }

    @DeleteMapping("/{id}/payments/{paymentId}")
    public GoldLoan deletePayment(@PathVariable Long id, @PathVariable Long paymentId) {
        return loans.deletePayment(CurrentUser.id(), id, paymentId);
    }

    @PostMapping("/{id}/close")
    public GoldLoan close(@PathVariable Long id, @RequestBody CloseInput in) {
        return loans.close(CurrentUser.id(), id, in);
    }

    @PostMapping("/{id}/reopen")
    public GoldLoan reopen(@PathVariable Long id) {
        return loans.reopen(CurrentUser.id(), id);
    }

    @PostMapping("/{id}/forfeit")
    public GoldLoan forfeit(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        return loans.forfeit(CurrentUser.id(), id, body == null ? null : body.get("note"));
    }

    @PostMapping("/{id}/reminded")
    public GoldLoan reminded(@PathVariable Long id) {
        return loans.markReminded(CurrentUser.id(), id);
    }

    @PutMapping("/{id}/signature")
    public GoldLoan signature(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return loans.setSignature(CurrentUser.id(), id, body.get("signature"));
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(@PathVariable Long id) {
        loans.delete(CurrentUser.id(), id);
        return Map.of("message", "Loan deleted");
    }
}
