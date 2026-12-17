package com.jbilling.service;

import com.jbilling.entity.BillingSettings;
import com.jbilling.entity.User;
import com.jbilling.repository.BillingSettingsRepository;
import com.jbilling.repository.UserRepository;
import com.jbilling.service.MarketRateService.MarketSnapshot;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:jbillingratetest;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.rates.scheduling-enabled=false"
})
@Transactional
class MarketRateServiceTest {

    @Autowired private ShopService shop;
    @Autowired private MarketRateService marketRates;
    @Autowired private UserRepository users;
    @Autowired private BillingSettingsRepository settingsRepo;

    private User createUser(String mobile) {
        User u = new User();
        u.setOwnerName("Rate Tester");
        u.setEmail(mobile + "@test.local");
        u.setMobile(mobile);
        u.setPassword("hashed");
        return users.save(u);
    }

    @Test
    void updating24kRateAutomaticallyDerives22k18kAnd14k() {
        User u = createUser("8880001111");
        BillingSettings updated = shop.updateRates(u.getId(), Map.of(
                "gold24Rate", 10000,
                "autoCalculateGold", true
        ));

        assertEquals(0, new BigDecimal("10000").compareTo(updated.getGold24Rate()));
        assertEquals(0, new BigDecimal("9160").compareTo(updated.getGold22Rate()));
        assertEquals(0, new BigDecimal("7500").compareTo(updated.getGold18Rate()));
        assertEquals(0, new BigDecimal("5850").compareTo(updated.getGold14Rate()));
        assertEquals(60, updated.getRateUpdateIntervalMinutes());
        assertTrue(Boolean.TRUE.equals(updated.getAutoSyncRates()));
    }

    @Test
    void syncRespectsOneHourIntervalAndAppliesMarketRatesWithPremium() {
        User u = createUser("8880002222");
        BillingSettings s = shop.settings(u.getId());
        s.setGold24Rate(new BigDecimal("8000"));
        s.setRateUpdateIntervalMinutes(60);
        s.setAutoSyncRates(true);
        s.setMarketPremiumPercent(new BigDecimal("5"));
        // Updated 20 minutes ago -> NOT due yet
        s.setRatesUpdatedAt(LocalDateTime.now().minusMinutes(20));
        settingsRepo.saveAndFlush(s);

        MarketSnapshot snap = new MarketSnapshot(
                new BigDecimal("10000"),
                new BigDecimal("120.00"),
                new BigDecimal("3500"),
                new BigDecimal("42"),
                new BigDecimal("90"),
                LocalDateTime.now(),
                "test",
                null
        );
        marketRates.setCachedSnapshotForTest(snap);

        assertEquals(0, marketRates.syncDueShops(snap));
        assertEquals(0, new BigDecimal("8000").compareTo(settingsRepo.findByUserId(u.getId()).orElseThrow().getGold24Rate()));

        // Move ratesUpdatedAt back to 65 minutes ago -> DUE now!
        s.setRatesUpdatedAt(LocalDateTime.now().minusMinutes(65));
        settingsRepo.saveAndFlush(s);

        Map<String, Object> overview = marketRates.getLiveOverview(u.getId(), false);
        BillingSettings synced = settingsRepo.findByUserId(u.getId()).orElseThrow();
        // 10000 + 5% = 10500; 22K = 9618, 18K = 7875, 14K = 6143; silver 120 + 5% = 126.00
        assertEquals(0, new BigDecimal("10500").compareTo(synced.getGold24Rate()));
        assertEquals(0, new BigDecimal("9618").compareTo(synced.getGold22Rate()));
        assertEquals(0, new BigDecimal("7875").compareTo(synced.getGold18Rate()));
        assertEquals(0, new BigDecimal("6143").compareTo(synced.getGold14Rate()));
        assertEquals(0, new BigDecimal("126.00").compareTo(synced.getSilverRate()));

        @SuppressWarnings("unchecked")
        Map<String, Object> shopView = (Map<String, Object>) overview.get("shop");
        long secLeft = ((Number) shopView.get("secondsUntilNextUpdate")).longValue();
        assertTrue(secLeft > 3500 && secLeft <= 3600);

        // Brand-new shop syncs immediately with default India market adjustment (17%) without waiting 1 hour
        User freshUser = createUser("8880003333");
        marketRates.getLiveOverview(freshUser.getId(), false);
        BillingSettings freshSynced = settingsRepo.findByUserId(freshUser.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("11700").compareTo(freshSynced.getGold24Rate()));
        assertEquals(0, new BigDecimal("10717").compareTo(freshSynced.getGold22Rate()));
    }
}
