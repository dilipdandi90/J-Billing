package com.jbilling.service;

import com.jbilling.entity.BillingSettings;
import com.jbilling.entity.ShopProfile;
import com.jbilling.entity.User;
import com.jbilling.exception.ApiException;
import com.jbilling.repository.BillingSettingsRepository;
import com.jbilling.repository.ShopProfileRepository;
import com.jbilling.repository.UserRepository;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/** Shop profile + billing settings (created lazily if missing). */
@Service
public class ShopService {

    private final UserRepository users;
    private final ShopProfileRepository profiles;
    private final BillingSettingsRepository settingsRepo;

    public ShopService(UserRepository users, ShopProfileRepository profiles,
                       BillingSettingsRepository settingsRepo) {
        this.users = users;
        this.profiles = profiles;
        this.settingsRepo = settingsRepo;
    }

    @Transactional
    public ShopProfile profile(Long userId) {
        return profiles.findByUserId(userId).orElseGet(() -> {
            ShopProfile p = new ShopProfile();
            p.setUser(user(userId));
            return profiles.save(p);
        });
    }

    @Transactional
    public ShopProfile updateProfile(Long userId, ShopProfile input, String ownerName) {
        ShopProfile p = profile(userId);
        BeanUtils.copyProperties(input, p, "id", "user");
        if (ownerName != null && !ownerName.isBlank()) {
            user(userId).setOwnerName(ownerName.trim());
        }
        return p;
    }

    @Transactional
    public BillingSettings settings(Long userId) {
        return settingsRepo.findByUserId(userId).map(ShopService::fillMissingDefaults).orElseGet(() -> {
            BillingSettings s = new BillingSettings();
            s.setUser(user(userId));
            return settingsRepo.save(s);
        });
    }

    /** Settings saved by an older version have no value for newer options: give them the defaults. */
    private static BillingSettings fillMissingDefaults(BillingSettings s) {
        org.springframework.beans.BeanWrapper target = new org.springframework.beans.BeanWrapperImpl(s);
        org.springframework.beans.BeanWrapper defaults = new org.springframework.beans.BeanWrapperImpl(new BillingSettings());
        for (java.beans.PropertyDescriptor pd : target.getPropertyDescriptors()) {
            String name = pd.getName();
            if (name.equals("user") || name.equals("id") || !target.isWritableProperty(name)) continue;
            if (target.getPropertyValue(name) == null && defaults.getPropertyValue(name) != null) {
                target.setPropertyValue(name, defaults.getPropertyValue(name));
            }
        }
        return s;
    }

    @Transactional
    public BillingSettings updateSettings(Long userId, BillingSettings input) {
        BillingSettings s = settings(userId);
        BeanUtils.copyProperties(input, s, "id", "user", "ratesUpdatedAt");
        if (s.getNextInvoiceNumber() == null || s.getNextInvoiceNumber() < 1) {
            s.setNextInvoiceNumber(1L);
        }
        s.setRatesUpdatedAt(LocalDateTime.now());
        return s;
    }

    /** Update the owner's custom lists (item types, silver purities). Only keys present are changed. */
    @Transactional
    public BillingSettings updateLists(Long userId, Map<String, String> body) {
        BillingSettings s = settings(userId);
        if (body.containsKey("itemTypes")) s.setItemTypes(cleanList(body.get("itemTypes"), 2000));
        if (body.containsKey("silverPurities")) s.setSilverPurities(cleanList(body.get("silverPurities"), 500));
        return s;
    }

    private static String cleanList(String raw, int max) {
        String cleaned = raw == null ? "" : java.util.Arrays.stream(raw.split(","))
                .map(String::trim).filter(t -> !t.isEmpty()).distinct()
                .collect(java.util.stream.Collectors.joining(","));
        if (cleaned.length() > max) throw com.jbilling.exception.ApiException.bad("List is too long");
        return cleaned;
    }

    /** Quick update of today's metal rates from the dashboard. */
    @Transactional
    public BillingSettings updateRates(Long userId, Map<String, BigDecimal> rates) {
        BillingSettings s = settings(userId);
        if (rates.get("gold24Rate") != null) s.setGold24Rate(rates.get("gold24Rate"));
        if (rates.get("gold22Rate") != null) s.setGold22Rate(rates.get("gold22Rate"));
        if (rates.get("gold18Rate") != null) s.setGold18Rate(rates.get("gold18Rate"));
        if (rates.get("gold14Rate") != null) s.setGold14Rate(rates.get("gold14Rate"));
        if (rates.get("silverRate") != null) s.setSilverRate(rates.get("silverRate"));
        if (rates.get("platinumRate") != null) s.setPlatinumRate(rates.get("platinumRate"));
        s.setRatesUpdatedAt(LocalDateTime.now());
        return s;
    }

    public User user(Long userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
    }
}
