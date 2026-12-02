package com.jbilling.controller;

import com.jbilling.config.CurrentUser;
import com.jbilling.entity.BillingSettings;
import com.jbilling.entity.ShopProfile;
import com.jbilling.service.ShopService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ShopController {

    private final ShopService shop;

    public ShopController(ShopService shop) {
        this.shop = shop;
    }

    @GetMapping("/profile")
    public ShopProfile profile() {
        return shop.profile(CurrentUser.id());
    }

    @PutMapping("/profile")
    public ShopProfile updateProfile(@RequestBody ShopProfile body,
                                     @RequestParam(required = false) String ownerName) {
        return shop.updateProfile(CurrentUser.id(), body, ownerName);
    }

    @GetMapping("/settings")
    public BillingSettings settings() {
        return shop.settings(CurrentUser.id());
    }

    @PutMapping("/settings")
    public BillingSettings updateSettings(@RequestBody BillingSettings body) {
        return shop.updateSettings(CurrentUser.id(), body);
    }

    /** Update only the owner's lists: { itemTypes?: "Ring,Chain", silverPurities?: "999,925" }. */
    @PatchMapping("/settings/lists")
    public BillingSettings updateLists(@RequestBody Map<String, String> body) {
        return shop.updateLists(CurrentUser.id(), body);
    }

    @PatchMapping("/settings/rates")
    public BillingSettings updateRates(@RequestBody Map<String, BigDecimal> rates) {
        return shop.updateRates(CurrentUser.id(), rates);
    }
}
