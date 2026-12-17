package com.jbilling.controller;

import com.jbilling.config.CurrentUser;
import com.jbilling.entity.StockItem;
import com.jbilling.service.StockService;
import com.jbilling.service.StockService.AdjustInput;
import com.jbilling.service.StockService.StockInput;
import com.jbilling.service.StockService.UnitInput;
import com.jbilling.service.StockService.UnitView;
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

    @GetMapping("/preview-prefix")
    public Map<String, Object> previewPrefix(@RequestParam(required = false) String name,
                                             @RequestParam(required = false) String prefix) {
        return stock.previewPrefix(CurrentUser.id(), name, prefix);
    }

    @GetMapping("/units/search")
    public List<UnitView> searchUnits(@RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "IN_STOCK") String status,
                                      @RequestParam(defaultValue = "50") int limit) {
        return stock.searchUnits(CurrentUser.id(), q, status, limit);
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable Long id) {
        return stock.detail(CurrentUser.id(), id);
    }

    @GetMapping("/{id}/units")
    public List<UnitView> units(@PathVariable Long id,
                                @RequestParam(required = false) String status,
                                @RequestParam(required = false) String q) {
        return stock.listUnits(CurrentUser.id(), id, status, q);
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

    @PutMapping("/units/{unitId}")
    public UnitView updateUnit(@PathVariable Long unitId, @RequestBody UnitInput in) {
        return stock.updateUnit(CurrentUser.id(), unitId, in);
    }

    @PostMapping("/units/{unitId}/remove")
    public Map<String, Object> removeUnit(@PathVariable Long unitId,
                                          @RequestBody(required = false) Map<String, String> body) {
        return stock.removeUnit(CurrentUser.id(), unitId, body == null ? null : body.get("note"));
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(@PathVariable Long id) {
        stock.delete(CurrentUser.id(), id);
        return Map.of("message", "Stock item deleted");
    }
}
