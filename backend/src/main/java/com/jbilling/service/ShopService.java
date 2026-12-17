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
import java.math.RoundingMode;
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
        BigDecimal prev24 = s.getGold24Rate();
        BigDecimal prev22 = s.getGold22Rate();
        BigDecimal prev18 = s.getGold18Rate();
        BigDecimal prev14 = s.getGold14Rate();
        BigDecimal prevAg = s.getSilverRate();
        BigDecimal prevPt = s.getPlatinumRate();

        BeanUtils.copyProperties(input, s, "id", "user", "ratesUpdatedAt");
        if (s.getNextInvoiceNumber() == null || s.getNextInvoiceNumber() < 1) {
            s.setNextInvoiceNumber(1L);
        }
        if (s.getAutoSyncRates() == null) s.setAutoSyncRates(true);
        if (s.getRateUpdateIntervalMinutes() == null || s.getRateUpdateIntervalMinutes() < 1) {
            s.setRateUpdateIntervalMinutes(60);
        } else if (s.getRateUpdateIntervalMinutes() > 1440) {
            s.setRateUpdateIntervalMinutes(1440);
        }
        if (s.getMarketPremiumPercent() == null) s.setMarketPremiumPercent(new BigDecimal("17"));
        if (s.getGold24Rate() != null && s.getGold24Rate().signum() > 0
                && (s.getGold22Rate() == null || s.getGold22Rate().signum() <= 0)) {
            applyGold24Rates(s, s.getGold24Rate());
        }
        boolean ratesChanged = !eq(prev24, s.getGold24Rate()) || !eq(prev22, s.getGold22Rate())
                || !eq(prev18, s.getGold18Rate()) || !eq(prev14, s.getGold14Rate())
                || !eq(prevAg, s.getSilverRate()) || !eq(prevPt, s.getPlatinumRate());
        if (ratesChanged) {
            s.setRatesUpdatedAt(LocalDateTime.now());
        }
        return s;
    }

    private static boolean eq(BigDecimal a, BigDecimal b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return a.compareTo(b) == 0;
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

    /** Quick update of today's metal rates from the dashboard; auto-derives 22K/18K/14K from 24K when requested or omitted. */
    @Transactional
    public BillingSettings updateRates(Long userId, Map<String, Object> rates) {
        BillingSettings s = settings(userId);
        BigDecimal g24 = dec(rates.get("gold24Rate"));
        BigDecimal g22 = dec(rates.get("gold22Rate"));
        BigDecimal g18 = dec(rates.get("gold18Rate"));
        BigDecimal g14 = dec(rates.get("gold14Rate"));
        boolean autoCalc = Boolean.TRUE.equals(rates.get("autoCalculateGold"));

        if (g24 != null) {
            s.setGold24Rate(g24);
            if (autoCalc || g22 == null) g22 = deriveGoldRate(g24, "0.916");
            if (autoCalc || g18 == null) g18 = deriveGoldRate(g24, "0.750");
            if (autoCalc || g14 == null) g14 = deriveGoldRate(g24, "0.585");
        }
        if (g22 != null) s.setGold22Rate(g22);
        if (g18 != null) s.setGold18Rate(g18);
        if (g14 != null) s.setGold14Rate(g14);

        BigDecimal silver = dec(rates.get("silverRate"));
        BigDecimal platinum = dec(rates.get("platinumRate"));
        BigDecimal premium = dec(rates.get("marketPremiumPercent"));
        if (silver != null) s.setSilverRate(silver);
        if (platinum != null) s.setPlatinumRate(platinum);
        if (premium != null) s.setMarketPremiumPercent(premium);

        if (rates.containsKey("autoSyncRates") && rates.get("autoSyncRates") instanceof Boolean b) {
            s.setAutoSyncRates(b);
        }
        BigDecimal interval = dec(rates.get("rateUpdateIntervalMinutes"));
        if (interval != null) {
            int mins = Math.max(1, Math.min(interval.intValue(), 1440));
            s.setRateUpdateIntervalMinutes(mins);
        }

        s.setRatesUpdatedAt(LocalDateTime.now());
        return s;
    }

    public static BigDecimal deriveGoldRate(BigDecimal gold24, String ratio) {
        if (gold24 == null) return BigDecimal.ZERO;
        return gold24.multiply(new BigDecimal(ratio)).setScale(0, RoundingMode.HALF_UP);
    }

    public static void applyGold24Rates(BillingSettings s, BigDecimal gold24) {
        s.setGold24Rate(gold24);
        s.setGold22Rate(deriveGoldRate(gold24, "0.916"));
        s.setGold18Rate(deriveGoldRate(gold24, "0.750"));
        s.setGold14Rate(deriveGoldRate(gold24, "0.585"));
    }

    private static BigDecimal dec(Object v) {
        if (v == null) return null;
        if (v instanceof BigDecimal bd) return bd;
        if (v instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) return null;
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            throw ApiException.bad("Invalid number: " + s);
        }
    }

    public User user(Long userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
    }
}
