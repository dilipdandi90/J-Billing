package com.jbilling.controller;

import com.jbilling.config.CurrentUser;
import com.jbilling.dto.InvoiceDtos.InvoiceRequest;
import com.jbilling.dto.InvoiceDtos.PaymentRequest;
import com.jbilling.entity.Invoice;
import com.jbilling.service.DashboardService;
import com.jbilling.service.InvoiceService;
import com.jbilling.service.InvoiceService.InvoiceSummary;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class InvoiceController {

    private final InvoiceService invoices;
    private final DashboardService dashboard;

    public InvoiceController(InvoiceService invoices, DashboardService dashboard) {
        this.invoices = invoices;
        this.dashboard = dashboard;
    }

    @GetMapping("/invoices")
    public List<InvoiceSummary> list(@RequestParam(required = false) String q,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return invoices.search(CurrentUser.id(), q, status, from, to);
    }

    @GetMapping("/invoices/{id}")
    public Invoice get(@PathVariable Long id) {
        return invoices.get(CurrentUser.id(), id);
    }

    @PostMapping("/invoices")
    public Invoice create(@Valid @RequestBody InvoiceRequest req) {
        return invoices.create(CurrentUser.id(), req);
    }

    @PutMapping("/invoices/{id}")
    public Invoice update(@PathVariable Long id, @Valid @RequestBody InvoiceRequest req) {
        return invoices.update(CurrentUser.id(), id, req);
    }

    @PostMapping("/invoices/{id}/payments")
    public Invoice addPayment(@PathVariable Long id, @RequestBody PaymentRequest req) {
        return invoices.addPayment(CurrentUser.id(), id, req);
    }

    @PutMapping("/invoices/{id}/signature")
    public Invoice signature(@PathVariable Long id, @RequestBody com.jbilling.dto.InvoiceDtos.SignatureRequest req) {
        return invoices.setSignature(CurrentUser.id(), id, req.signature(), req.type(), Boolean.TRUE.equals(req.saveAsDefault()));
    }

    @PutMapping("/invoices/{id}/owner-signature")
    public Invoice ownerSignature(@PathVariable Long id, @RequestBody com.jbilling.dto.InvoiceDtos.SignatureRequest req) {
        return invoices.setSignature(CurrentUser.id(), id, req.signature(), "OWNER", Boolean.TRUE.equals(req.saveAsDefault()));
    }

    @DeleteMapping("/invoices/{id}")
    public Map<String, String> delete(@PathVariable Long id) {
        invoices.delete(CurrentUser.id(), id);
        return Map.of("message", "Invoice deleted");
    }

    /** Public, login-free bill view for sharing with customers. */
    @GetMapping("/public/bills/{token}")
    public Map<String, Object> publicBill(@PathVariable String token) {
        return invoices.publicView(token);
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        return dashboard.summary(CurrentUser.id());
    }
}
