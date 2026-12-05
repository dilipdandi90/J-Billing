package com.jbilling.controller;

import com.jbilling.config.CurrentUser;
import com.jbilling.entity.StockItem;
import com.jbilling.service.StockService;
import com.jbilling.service.StockService.AdjustInput;
import com.jbilling.service.StockService.StockInput;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/stock")
public class StockController {

    private final StockService stock;

    public StockController(StockService stock) {
        this.stock = stock;
    }

    @GetMapping
    public List<StockItem> list(@RequestParam(required = false) String q, @RequestParam(required = false) String metal) {
        return stock.list(CurrentUser.id(), q, metal);
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        return stock.summary(CurrentUser.id());
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable Long id) {
        return stock.detail(CurrentUser.id(), id);
    }

    @PostMapping
    public StockItem create(@RequestBody StockInput in) {
        return stock.create(CurrentUser.id(), in);
    }

    @PutMapping("/{id}")
    public StockItem update(@PathVariable Long id, @RequestBody StockInput in) {
        return stock.update(CurrentUser.id(), id, in);
    }

    @PostMapping("/{id}/adjust")
    public StockItem adjust(@PathVariable Long id, @RequestBody AdjustInput in) {
        return stock.adjust(CurrentUser.id(), id, in);
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(@PathVariable Long id) {
        stock.delete(CurrentUser.id(), id);
        return Map.of("message", "Stock item deleted");
    }
}
