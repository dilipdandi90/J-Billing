package com.jbilling.service;

import com.jbilling.entity.Invoice;
import com.jbilling.entity.InvoiceItem;
import com.jbilling.repository.CustomerRepository;
import com.jbilling.repository.InvoiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class DashboardService {

    private final InvoiceRepository invoices;
    private final CustomerRepository customers;
    private final LoanService loans;
    private final StockService stock;

    public DashboardService(InvoiceRepository invoices, CustomerRepository customers, LoanService loans, StockService stock) {
        this.invoices = invoices;
        this.customers = customers;
        this.loans = loans;
        this.stock = stock;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(Long userId) {
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate weekStart = today.minusDays(6);
        LocalDate from = weekStart.isBefore(monthStart) ? weekStart : monthStart;

        List<Invoice> range = invoices.findInRange(userId, from, today);

        BigDecimal todaySales = BigDecimal.ZERO, monthSales = BigDecimal.ZERO;
        BigDecimal monthGold = BigDecimal.ZERO, monthSilver = BigDecimal.ZERO, monthGst = BigDecimal.ZERO;
        int todayCount = 0, monthCount = 0;
        Map<LocalDate, BigDecimal> daily = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) daily.put(today.minusDays(i), BigDecimal.ZERO);

        for (Invoice inv : range) {
            LocalDate d = inv.getInvoiceDate();
            if (d.equals(today)) {
                todaySales = todaySales.add(inv.getGrandTotal());
                todayCount++;
            }
            if (!d.isBefore(monthStart)) {
                monthSales = monthSales.add(inv.getGrandTotal());
                monthGst = monthGst.add(inv.getCgst()).add(inv.getSgst()).add(inv.getIgst());
                monthCount++;
                for (InvoiceItem it : inv.getItems()) {
                    if ("GOLD".equals(it.getMetal())) monthGold = monthGold.add(it.getNetWeight());
                    else if ("SILVER".equals(it.getMetal())) monthSilver = monthSilver.add(it.getNetWeight());
                }
            }
            daily.computeIfPresent(d, (k, v) -> v.add(inv.getGrandTotal()));
        }

        List<Map<String, Object>> chart = new ArrayList<>();
        daily.forEach((d, v) -> chart.add(Map.of("date", d.toString(), "total", v)));

        List<Map<String, Object>> recent = new ArrayList<>();
        for (Invoice i : invoices.findTop8ByUserIdOrderByIdDesc(userId)) {
            Map<String, Object> m = new HashMap<>();
            m.put("id", i.getId());
            m.put("invoiceNumber", i.getInvoiceNumber());
            m.put("invoiceDate", i.getInvoiceDate());
            m.put("customerName", i.getCustomerName());
            m.put("grandTotal", i.getGrandTotal());
            m.put("status", i.getStatus());
            recent.add(m);
        }

        Map<String, Object> out = new HashMap<>();
        out.put("todaySales", todaySales);
        out.put("todayCount", todayCount);
        out.put("monthSales", monthSales);
        out.put("monthCount", monthCount);
        out.put("monthGoldWeight", monthGold);
        out.put("monthSilverWeight", monthSilver);
        out.put("monthGst", monthGst);
        out.put("outstanding", invoices.totalOutstanding(userId));
        out.put("totalInvoices", invoices.countByUserId(userId));
        out.put("totalCustomers", customers.countByUserId(userId));
        out.put("last7Days", chart);
        out.put("recent", recent);
        out.put("loans", loans.stats(userId));
        out.put("stock", stock.summary(userId));
        return out;
    }
}
