package com.jbilling.controller;

import com.jbilling.config.CurrentUser;
import com.jbilling.entity.Customer;
import com.jbilling.exception.ApiException;
import com.jbilling.repository.CustomerRepository;
import com.jbilling.service.InvoiceService;
import com.jbilling.service.ShopService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerRepository customers;
    private final ShopService shop;
    private final InvoiceService invoices;

    public CustomerController(CustomerRepository customers, ShopService shop, InvoiceService invoices) {
        this.customers = customers;
        this.shop = shop;
        this.invoices = invoices;
    }

    @GetMapping
    public List<Customer> list(@RequestParam(required = false) String q) {
        return customers.search(CurrentUser.id(), q == null ? null : q.trim());
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable Long id) {
        Long uid = CurrentUser.id();
        Customer c = find(uid, id);
        return Map.of("customer", c, "invoices", invoices.forCustomer(uid, id));
    }

    @PostMapping
    @Transactional
    public Customer create(@RequestBody Customer body) {
        validate(body);
        Long uid = CurrentUser.id();
        if (body.getMobile() != null && !body.getMobile().isBlank()
                && customers.findFirstByUserIdAndMobile(uid, body.getMobile().trim()).isPresent()) {
            throw ApiException.bad("A customer with this mobile already exists");
        }
        Customer c = new Customer();
        copy(body, c);
        c.setUser(shop.user(uid));
        return customers.save(c);
    }

    @PutMapping("/{id}")
    @Transactional
    public Customer update(@PathVariable Long id, @RequestBody Customer body) {
        validate(body);
        Customer c = find(CurrentUser.id(), id);
        copy(body, c);
        return customers.save(c);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public Map<String, String> delete(@PathVariable Long id) {
        customers.delete(find(CurrentUser.id(), id));
        return Map.of("message", "Customer deleted");
    }

    private Customer find(Long uid, Long id) {
        return customers.findByIdAndUserId(id, uid).orElseThrow(() -> ApiException.notFound("Customer"));
    }

    private static void validate(Customer c) {
        if (c.getName() == null || c.getName().isBlank()) throw ApiException.bad("Customer name is required");
    }

    private static void copy(Customer from, Customer to) {
        to.setName(from.getName().trim());
        to.setMobile(trim(from.getMobile()));
        to.setEmail(trim(from.getEmail()));
        to.setAddress(trim(from.getAddress()));
        to.setGstin(from.getGstin() == null ? null : from.getGstin().trim().toUpperCase());
        to.setPan(from.getPan() == null ? null : from.getPan().trim().toUpperCase());
        to.setNotes(trim(from.getNotes()));
    }

    private static String trim(String s) {
        return s == null ? null : s.trim();
    }
}
