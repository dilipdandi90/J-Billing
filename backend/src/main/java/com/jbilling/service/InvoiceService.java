package com.jbilling.service;

import com.jbilling.dto.InvoiceDtos.*;
import com.jbilling.entity.*;
import com.jbilling.exception.ApiException;
import com.jbilling.repository.CustomerRepository;
import com.jbilling.repository.InvoiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InvoiceService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final InvoiceRepository invoices;
    private final CustomerRepository customers;
    private final ShopService shop;
    private final StockService stock;

    public InvoiceService(InvoiceRepository invoices, CustomerRepository customers, ShopService shop, StockService stock) {
        this.invoices = invoices;
        this.customers = customers;
        this.shop = shop;
        this.stock = stock;
    }

    /** Lightweight row for the invoice list. */
    public record InvoiceSummary(Long id, String invoiceNumber, LocalDate invoiceDate, String customerName,
                                 String customerMobile, int itemCount, BigDecimal grandTotal,
                                 BigDecimal amountPaid, BigDecimal balanceDue, String status, String paymentMode) {
        static InvoiceSummary of(Invoice i) {
            return new InvoiceSummary(i.getId(), i.getInvoiceNumber(), i.getInvoiceDate(), i.getCustomerName(),
                    i.getCustomerMobile(), i.getItems().size(), i.getGrandTotal(), i.getAmountPaid(),
                    i.getBalanceDue(), i.getStatus(), i.getPaymentMode());
        }
    }

    // ------------------------------------------------------------------ queries

    @Transactional(readOnly = true)
    public List<InvoiceSummary> search(Long userId, String q, String status, LocalDate from, LocalDate to) {
        // Never pass nulls into the query: PostgreSQL cannot infer the type of a null parameter
        return invoices.search(userId,
                        q == null ? "" : q.trim(),
                        status == null ? "" : status,
                        from == null ? LocalDate.of(1900, 1, 1) : from,
                        to == null ? LocalDate.of(9999, 12, 31) : to)
                .stream().map(InvoiceSummary::of).toList();
    }

    @Transactional
    public Invoice get(Long userId, Long id) {
        Invoice inv = invoices.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Invoice"));
        ensureShareToken(inv);          // older invoices get a token on first view
        inv.getItems().size();          // initialise lazy collections before leaving the transaction
        inv.getExchangeItems().size();
        return inv;
    }

    /** Public bill view by share token: invoice + shop profile + display settings. */
    @Transactional
    public Map<String, Object> publicView(String token) {
        Invoice inv = invoices.findByShareToken(token).orElseThrow(() -> ApiException.notFound("Bill"));
        inv.getItems().size();
        inv.getExchangeItems().size();
        Long ownerId = inv.getUser().getId();
        return Map.of("invoice", inv, "profile", shop.profile(ownerId), "settings", shop.settings(ownerId));
    }

    private static void ensureShareToken(Invoice inv) {
        if (inv.getShareToken() == null) {
            inv.setShareToken(UUID.randomUUID().toString().replace("-", ""));
        }
    }

    @Transactional(readOnly = true)
    public List<InvoiceSummary> forCustomer(Long userId, Long customerId) {
        return invoices.findByUserIdAndCustomerIdOrderByInvoiceDateDescIdDesc(userId, customerId)
                .stream().map(InvoiceSummary::of).toList();
    }

    // ------------------------------------------------------------------ commands

    @Transactional
    public Invoice create(Long userId, InvoiceRequest req) {
        BillingSettings s = shop.settings(userId);
        Invoice inv = new Invoice();
        inv.setUser(shop.user(userId));
        inv.setInvoiceNumber(nextNumber(userId, s));
        ensureShareToken(inv);
        apply(userId, inv, req, s);
        invoices.save(inv);
        stock.applySale(userId, inv);
        return inv;
    }

    @Transactional
    public Invoice update(Long userId, Long id, InvoiceRequest req) {
        Invoice inv = invoices.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Invoice"));
        stock.reverseSale(userId, inv, "Bill edited");
        apply(userId, inv, req, shop.settings(userId));
        inv.setUpdatedAt(LocalDateTime.now());
        stock.applySale(userId, inv);
        return inv;
    }

    @Transactional
    public Invoice addPayment(Long userId, Long id, PaymentRequest req) {
        Invoice inv = get(userId, id);
        BigDecimal amount = nz(req.amount());
        if (amount.signum() <= 0) throw ApiException.bad("Payment amount must be greater than zero");
        if (amount.compareTo(inv.getBalanceDue()) > 0) {
            throw ApiException.bad("Payment exceeds balance due");
        }
        inv.setAmountPaid(money(inv.getAmountPaid().add(amount)));
        if (req.mode() != null && !req.mode().isBlank() && !req.mode().equals(inv.getPaymentMode())) {
            inv.setPaymentMode(inv.getPaymentMode() == null ? req.mode() : "MIXED");
        }
        updatePaymentStatus(inv);
        inv.setUpdatedAt(LocalDateTime.now());
        return inv;
    }

    @Transactional
    public Invoice setSignature(Long userId, Long id, String signature) {
        return setSignature(userId, id, signature, "CUSTOMER", false);
    }

    @Transactional
    public Invoice setSignature(Long userId, Long id, String signature, String type, boolean saveAsDefault) {
        Invoice inv = get(userId, id);
        boolean clear = signature == null || signature.isBlank();
        if (!clear && (!signature.startsWith("data:image/") || signature.length() > 1_900_000)) {
            throw ApiException.bad("Invalid signature image");
        }
        if ("OWNER".equalsIgnoreCase(type)) {
            inv.setOwnerSignature(clear ? null : signature);
            inv.setOwnerSignedAt(clear ? null : LocalDateTime.now());
            if (!clear && saveAsDefault) {
                shop.profile(userId).setSignature(signature);
            }
        } else {
            inv.setCustomerSignature(clear ? null : signature);
            inv.setSignedAt(clear ? null : LocalDateTime.now());
        }
        return inv;
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Invoice inv = invoices.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Invoice"));
        stock.reverseSale(userId, inv, "Bill deleted");
        invoices.delete(inv);
    }

    // ------------------------------------------------------------------ calculation

    private void apply(Long userId, Invoice inv, InvoiceRequest req, BillingSettings s) {
        inv.setInvoiceDate(req.invoiceDate() != null ? req.invoiceDate() : LocalDate.now());
        attachCustomer(userId, inv, req.customer());

        // ---- items ----
        inv.getItems().clear();
        BigDecimal metalTotal = BigDecimal.ZERO, makingTotal = BigDecimal.ZERO, other = BigDecimal.ZERO;
        for (ItemInput in : req.items()) {
            InvoiceItem it = new InvoiceItem();
            it.setInvoice(inv);
            it.setDescription(blankTo(in.description(), "Item"));
            it.setMetal(blankTo(in.metal(), "GOLD"));
            it.setPurity(in.purity());
            it.setHsn(blankTo(in.hsn(), "SILVER".equals(it.getMetal()) ? s.getSilverHsn() : s.getGoldHsn()));
            it.setHuid(in.huid());
            it.setStockItemId(in.stockItemId());
            it.setStockUnitId(in.stockUnitId());
            it.setSerialNumber(in.serialNumber());
            it.setPieces(in.stockUnitId() != null ? 1 : (in.pieces() == null || in.pieces() < 1 ? 1 : in.pieces()));

            BigDecimal gross = weight(in.grossWeight());
            BigDecimal stone = weight(in.stoneWeight());
            BigDecimal net = in.netWeight() != null && in.netWeight().signum() > 0
                    ? weight(in.netWeight()) : weight(gross.subtract(stone).max(BigDecimal.ZERO));
            it.setGrossWeight(gross);
            it.setStoneWeight(stone);
            it.setNetWeight(net);

            BigDecimal rate = nz(in.rate());
            BigDecimal metalValue = money(net.multiply(rate));
            it.setRate(rate);
            it.setMetalValue(metalValue);

            String mType = blankTo(in.makingType(), s.getDefaultMakingType());
            BigDecimal mVal = nz(in.makingValue());
            BigDecimal making = switch (mType) {
                case "PER_GRAM" -> money(net.multiply(mVal));
                case "FIXED" -> money(mVal);
                default -> money(metalValue.multiply(mVal).divide(HUNDRED, 4, RoundingMode.HALF_UP));
            };
            it.setMakingType(mType);
            it.setMakingValue(mVal);
            it.setMakingAmount(making);
            it.setStoneCharges(money(nz(in.stoneCharges())));
            it.setHallmarkCharges(money(nz(in.hallmarkCharges())));
            it.setAmount(money(metalValue.add(making).add(it.getStoneCharges()).add(it.getHallmarkCharges())));

            metalTotal = metalTotal.add(metalValue);
            makingTotal = makingTotal.add(making);
            other = other.add(it.getStoneCharges()).add(it.getHallmarkCharges());
            inv.getItems().add(it);
        }
        BigDecimal subTotal = money(metalTotal.add(makingTotal).add(other));
        BigDecimal discount = money(nz(req.discount()).max(BigDecimal.ZERO).min(subTotal));
        BigDecimal taxable = money(subTotal.subtract(discount));

        // ---- GST ----
        String gstType = s.isGstEnabled() ? blankTo(req.gstType(), s.getDefaultGstType()) : "NONE";
        BigDecimal gstPct = "NONE".equals(gstType) ? BigDecimal.ZERO : nz(s.getGstPercent());
        BigDecimal gst = money(taxable.multiply(gstPct).divide(HUNDRED, 4, RoundingMode.HALF_UP));
        BigDecimal cgst = BigDecimal.ZERO, sgst = BigDecimal.ZERO, igst = BigDecimal.ZERO;
        if ("IGST".equals(gstType)) {
            igst = gst;
        } else if ("CGST_SGST".equals(gstType)) {
            cgst = money(gst.divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP));
            sgst = money(gst.subtract(cgst));
        }
        BigDecimal totalWithTax = money(taxable.add(cgst).add(sgst).add(igst));

        // ---- old gold exchange ----
        inv.getExchangeItems().clear();
        BigDecimal exchangeTotal = BigDecimal.ZERO;
        if (req.exchangeItems() != null) {
            for (ExchangeInput ex : req.exchangeItems()) {
                BigDecimal w = weight(ex.weight());
                if (w.signum() <= 0) continue;
                ExchangeItem e = new ExchangeItem();
                e.setInvoice(inv);
                e.setDescription(blankTo(ex.description(), "Old Gold"));
                e.setMetal(blankTo(ex.metal(), "GOLD"));
                e.setPurity(ex.purity());
                e.setWeight(w);
                e.setDeductionPercent(nz(ex.deductionPercent()));
                e.setRate(nz(ex.rate()));
                BigDecimal effective = w.multiply(HUNDRED.subtract(e.getDeductionPercent()))
                        .divide(HUNDRED, 6, RoundingMode.HALF_UP);
                e.setValue(money(effective.multiply(e.getRate())));
                exchangeTotal = exchangeTotal.add(e.getValue());
                inv.getExchangeItems().add(e);
            }
        }
        exchangeTotal = money(exchangeTotal);

        BigDecimal beforeRound = totalWithTax.subtract(exchangeTotal);
        BigDecimal grand = s.isRoundOff() ? beforeRound.setScale(0, RoundingMode.HALF_UP) : money(beforeRound);
        BigDecimal roundOff = money(grand.subtract(beforeRound));

        inv.setMetalTotal(money(metalTotal));
        inv.setMakingTotal(money(makingTotal));
        inv.setOtherCharges(money(other));
        inv.setSubTotal(subTotal);
        inv.setDiscount(discount);
        inv.setTaxableAmount(taxable);
        inv.setGstType(gstType);
        inv.setGstPercent(gstPct);
        inv.setCgst(cgst);
        inv.setSgst(sgst);
        inv.setIgst(igst);
        inv.setTotalWithTax(totalWithTax);
        inv.setExchangeTotal(exchangeTotal);
        inv.setRoundOff(roundOff);
        inv.setGrandTotal(money(grand));

        // ---- payment ----
        inv.setPaymentMode(blankTo(req.paymentMode(), "CASH"));
        BigDecimal paid = req.amountPaid() == null ? inv.getGrandTotal() : money(req.amountPaid());
        inv.setAmountPaid(paid.max(BigDecimal.ZERO).min(inv.getGrandTotal().max(BigDecimal.ZERO)));
        inv.setNotes(req.notes());
        if (req.ownerSignature() != null && !req.ownerSignature().isBlank()) {
            if (!req.ownerSignature().startsWith("data:image/") || req.ownerSignature().length() > 1_900_000) {
                throw ApiException.bad("Invalid owner signature image");
            }
            inv.setOwnerSignature(req.ownerSignature());
            inv.setOwnerSignedAt(LocalDateTime.now());
        }
        updatePaymentStatus(inv);
    }

    private void updatePaymentStatus(Invoice inv) {
        BigDecimal balance = money(inv.getGrandTotal().subtract(inv.getAmountPaid()).max(BigDecimal.ZERO));
        inv.setBalanceDue(balance);
        if (balance.signum() == 0) inv.setStatus("PAID");
        else if (inv.getAmountPaid().signum() > 0) inv.setStatus("PARTIAL");
        else inv.setStatus("UNPAID");
    }

    private void attachCustomer(Long userId, Invoice inv, CustomerInput c) {
        if (c == null || c.name() == null || c.name().isBlank()) {
            inv.setCustomerId(null);
            inv.setCustomerName("Walk-in Customer");
            inv.setCustomerMobile(null);
            inv.setCustomerAddress(null);
            inv.setCustomerGstin(null);
            return;
        }
        Customer customer = null;
        if (c.id() != null) {
            customer = customers.findByIdAndUserId(c.id(), userId).orElse(null);
        }
        if (customer == null && c.mobile() != null && !c.mobile().isBlank()) {
            customer = customers.findFirstByUserIdAndMobile(userId, c.mobile().trim()).orElse(null);
        }
        if (customer == null && c.mobile() != null && !c.mobile().isBlank()) {
            customer = new Customer();
            customer.setUser(shop.user(userId));
        }
        if (customer != null) {
            customer.setName(c.name().trim());
            customer.setMobile(c.mobile() == null ? null : c.mobile().trim());
            if (c.address() != null && !c.address().isBlank()) customer.setAddress(c.address().trim());
            if (c.gstin() != null && !c.gstin().isBlank()) customer.setGstin(c.gstin().trim().toUpperCase());
            customers.save(customer);
            inv.setCustomerId(customer.getId());
        } else {
            inv.setCustomerId(null);
        }
        inv.setCustomerName(c.name().trim());
        inv.setCustomerMobile(c.mobile());
        inv.setCustomerAddress(c.address());
        inv.setCustomerGstin(c.gstin() == null ? null : c.gstin().toUpperCase());
    }

    private String nextNumber(Long userId, BillingSettings s) {
        long n = s.getNextInvoiceNumber() == null ? 1 : s.getNextInvoiceNumber();
        String prefix = s.getInvoicePrefix() == null ? "" : s.getInvoicePrefix();
        String number;
        do {
            number = prefix + String.format("%04d", n++);
        } while (invoices.existsByUserIdAndInvoiceNumber(userId, number));
        s.setNextInvoiceNumber(n);
        return number;
    }

    // ------------------------------------------------------------------ helpers

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal weight(BigDecimal v) {
        return nz(v).setScale(3, RoundingMode.HALF_UP);
    }

    private static String blankTo(String v, String def) {
        return v == null || v.isBlank() ? def : v.trim();
    }
}
