package com.jbilling.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jbilling.entity.BillingSettings;
import com.jbilling.exception.ApiException;
import com.jbilling.repository.BillingSettingsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fetches actual live gold & silver market rates every 1 minute (cached)
 * and updates shop billing rates automatically on each shop's configured interval (default: 1 hour).
 */
@Service
public class MarketRateService {

    private static final Logger log = LoggerFactory.getLogger(MarketRateService.class);
    private static final BigDecimal TROY_OZ_GRAMS = new BigDecimal("31.1034768");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final long CACHE_TTL_SECONDS = 55;

    public record MarketSnapshot(
            BigDecimal gold24PerGram,
            BigDecimal silverPerGram,
            BigDecimal xauUsd,
            BigDecimal xagUsd,
            BigDecimal usdInr,
            LocalDateTime fetchedAt,
            String source,
            String error
    ) {
    }

    private final BillingSettingsRepository settingsRepo;
    private final ShopService shop;
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final boolean schedulingEnabled;

    private volatile MarketSnapshot cached;
    private final Object fetchLock = new Object();

    public MarketRateService(
            BillingSettingsRepository settingsRepo,
            ShopService shop,
            ObjectMapper mapper,
            @Value("${app.rates.scheduling-enabled:true}") boolean schedulingEnabled
    ) {
        this.settingsRepo = settingsRepo;
        this.shop = shop;
        this.mapper = mapper;
        this.schedulingEnabled = schedulingEnabled;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /** Runs every 1 minute: refreshes the live market cache and updates any shops whose 1-hour interval elapsed. */
    @Scheduled(fixedRate = 60_000, initialDelay = 1_000)
    public void scheduledMinuteTick() {
        if (!schedulingEnabled) return;
        MarketSnapshot snap = getLiveMarketSnapshot(true);
        if (snap != null && snap.gold24PerGram() != null) {
            syncDueShops(snap);
        }
    }

    /** Syncs every shop with autoSyncRates=true whose configured interval (default 60 min) has elapsed. */
    @Transactional
    public int syncDueShops(MarketSnapshot snap) {
        if (snap == null || snap.gold24PerGram() == null) return 0;
        LocalDateTime now = LocalDateTime.now();
        int updated = 0;
        for (BillingSettings s : settingsRepo.findAll()) {
            if (isDueForSync(s, now)) {
                applySnapshotToShop(s, snap, now);
                updated++;
            }
        }
        return updated;
    }

    /** Returns live market rates (refreshed every 1 min) + current shop rates & countdown. */
    @Transactional
    public Map<String, Object> getLiveOverview(Long userId, boolean forceMarketRefresh) {
        BillingSettings s = shop.settings(userId);
        MarketSnapshot snap = getLiveMarketSnapshot(forceMarketRefresh);
        LocalDateTime now = LocalDateTime.now();

        if (snap != null && snap.gold24PerGram() != null && isDueForSync(s, now)) {
            applySnapshotToShop(s, snap, now);
        }

        return buildOverview(s, snap, now);
    }

    /** Immediately refreshes live market rate and applies it to the shop (resets the 1-hour timer). */
    @Transactional
    public Map<String, Object> syncShopNow(Long userId) {
        BillingSettings s = shop.settings(userId);
        MarketSnapshot snap = getLiveMarketSnapshot(true);
        if (snap == null || snap.gold24PerGram() == null) {
            throw ApiException.bad("Live market rate is temporarily unavailable" + (snap != null && snap.error() != null ? ": " + snap.error() : ""));
        }
        LocalDateTime now = LocalDateTime.now();
        applySnapshotToShop(s, snap, now);
        return buildOverview(s, snap, now);
    }

    public MarketSnapshot getLiveMarketSnapshot(boolean forceIfStale) {
        MarketSnapshot cur = this.cached;
        LocalDateTime now = LocalDateTime.now();
        long minAge = forceIfStale ? 10 : CACHE_TTL_SECONDS;
        if (cur != null && cur.gold24PerGram() != null && cur.fetchedAt() != null
                && ChronoUnit.SECONDS.between(cur.fetchedAt(), now) < minAge) {
            return cur;
        }

        synchronized (fetchLock) {
            cur = this.cached;
            now = LocalDateTime.now();
            if (cur != null && cur.gold24PerGram() != null && cur.fetchedAt() != null
                    && ChronoUnit.SECONDS.between(cur.fetchedAt(), now) < minAge) {
                return cur;
            }
            try {
                MarketSnapshot fresh = fetchFromLiveApis();
                this.cached = fresh;
                return fresh;
            } catch (Exception e) {
                log.warn("Failed to fetch live gold/silver rate: {}", e.getMessage());
                if (cur != null && cur.gold24PerGram() != null) {
                    return new MarketSnapshot(
                            cur.gold24PerGram(), cur.silverPerGram(), cur.xauUsd(), cur.xagUsd(),
                            cur.usdInr(), cur.fetchedAt(), cur.source(), e.getMessage()
                    );
                }
                return new MarketSnapshot(null, null, null, null, null, now, "unavailable", e.getMessage());
            }
        }
    }

    /** Test/override hook for deterministic unit testing without network calls. */
    void setCachedSnapshotForTest(MarketSnapshot snapshot) {
        this.cached = snapshot;
    }

    // ------------------------------------------------------------------ internals

    private Map<String, Object> buildOverview(BillingSettings s, MarketSnapshot snap, LocalDateTime now) {
        int intervalMin = intervalMinutes(s);
        boolean autoSync = !Boolean.FALSE.equals(s.getAutoSyncRates());
        LocalDateTime updatedAt = s.getRatesUpdatedAt() != null ? s.getRatesUpdatedAt() : now;
        LocalDateTime nextUpdateAt = autoSync ? updatedAt.plusMinutes(intervalMin) : null;
        long secLeft = nextUpdateAt != null ? Math.max(0L, ChronoUnit.SECONDS.between(now, nextUpdateAt)) : 0L;

        BigDecimal premiumPct = s.getMarketPremiumPercent() == null ? new BigDecimal("17") : s.getMarketPremiumPercent();
        BigDecimal marketGold24 = snap != null && snap.gold24PerGram() != null
                ? applyPremium(snap.gold24PerGram(), premiumPct).setScale(0, RoundingMode.HALF_UP)
                : null;
        BigDecimal marketSilver = snap != null && snap.silverPerGram() != null
                ? applyPremium(snap.silverPerGram(), premiumPct).setScale(2, RoundingMode.HALF_UP)
                : null;

        Map<String, Object> market = new LinkedHashMap<>();
        market.put("gold24Rate", marketGold24);
        market.put("gold22Rate", marketGold24 != null ? ShopService.deriveGoldRate(marketGold24, "0.916") : null);
        market.put("gold18Rate", marketGold24 != null ? ShopService.deriveGoldRate(marketGold24, "0.750") : null);
        market.put("gold14Rate", marketGold24 != null ? ShopService.deriveGoldRate(marketGold24, "0.585") : null);
        market.put("silverRate", marketSilver);
        market.put("spotGold24Rate", snap != null ? snap.gold24PerGram() : null);
        market.put("xauUsd", snap != null ? snap.xauUsd() : null);
        market.put("xagUsd", snap != null ? snap.xagUsd() : null);
        market.put("usdInr", snap != null ? snap.usdInr() : null);
        market.put("fetchedAt", snap != null ? snap.fetchedAt() : null);
        market.put("ageSeconds", snap != null && snap.fetchedAt() != null ? Math.max(0L, ChronoUnit.SECONDS.between(snap.fetchedAt(), now)) : null);
        market.put("source", snap != null ? snap.source() : "unavailable");
        market.put("error", snap != null ? snap.error() : null);

        Map<String, Object> shopRates = new LinkedHashMap<>();
        shopRates.put("gold24Rate", s.getGold24Rate());
        shopRates.put("gold22Rate", s.getGold22Rate());
        shopRates.put("gold18Rate", s.getGold18Rate());
        shopRates.put("gold14Rate", s.getGold14Rate());
        shopRates.put("silverRate", s.getSilverRate());
        shopRates.put("platinumRate", s.getPlatinumRate());
        shopRates.put("ratesUpdatedAt", updatedAt);
        shopRates.put("autoSyncRates", autoSync);
        shopRates.put("rateUpdateIntervalMinutes", intervalMin);
        shopRates.put("marketPremiumPercent", premiumPct);
        shopRates.put("nextUpdateAt", nextUpdateAt);
        shopRates.put("secondsUntilNextUpdate", secLeft);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("market", market);
        out.put("shop", shopRates);
        out.put("settings", s);
        return out;
    }

    private static final BigDecimal DEFAULT_OLD_24K = new BigDecimal("7800");
    private static final BigDecimal DEFAULT_OLD_22K = new BigDecimal("7150");
    private static final BigDecimal DEFAULT_BASE_24K = new BigDecimal("12800");

    static boolean isDueForSync(BillingSettings s, LocalDateTime now) {
        if (Boolean.FALSE.equals(s.getAutoSyncRates())) return false;
        if (s.getRatesUpdatedAt() == null) return true;
        // Replace initial placeholder defaults immediately on first live sync
        if (s.getGold24Rate() != null && s.getGold22Rate() != null
                && s.getGold24Rate().compareTo(DEFAULT_OLD_24K) == 0
                && s.getGold22Rate().compareTo(DEFAULT_OLD_22K) == 0) {
            return true;
        }
        if (s.getGold24Rate() != null && s.getGold24Rate().compareTo(DEFAULT_BASE_24K) == 0
                && s.getRatesUpdatedAt().isAfter(now.minusMinutes(1))) {
            return true;
        }
        int intervalMin = intervalMinutes(s);
        return !s.getRatesUpdatedAt().plusMinutes(intervalMin).isAfter(now);
    }

    private static int intervalMinutes(BillingSettings s) {
        Integer raw = s.getRateUpdateIntervalMinutes();
        if (raw == null || raw < 1) return 60;
        return Math.min(raw, 1440);
    }

    private void applySnapshotToShop(BillingSettings s, MarketSnapshot snap, LocalDateTime now) {
        BigDecimal premiumPct = s.getMarketPremiumPercent() == null ? new BigDecimal("17") : s.getMarketPremiumPercent();
        BigDecimal g24 = applyPremium(snap.gold24PerGram(), premiumPct).setScale(0, RoundingMode.HALF_UP);
        ShopService.applyGold24Rates(s, g24);
        if (snap.silverPerGram() != null) {
            s.setSilverRate(applyPremium(snap.silverPerGram(), premiumPct).setScale(2, RoundingMode.HALF_UP));
        }
        s.setRatesUpdatedAt(now);
    }

    private static BigDecimal applyPremium(BigDecimal base, BigDecimal premiumPct) {
        if (base == null) return BigDecimal.ZERO;
        if (premiumPct == null || premiumPct.signum() == 0) return base;
        return base.multiply(HUNDRED.add(premiumPct)).divide(HUNDRED, 4, RoundingMode.HALF_UP);
    }

    private MarketSnapshot fetchFromLiveApis() throws Exception {
        JsonNode xau = getJson("https://api.gold-api.com/price/XAU");
        BigDecimal xauUsd = decimalField(xau, "price");
        if (xauUsd == null || xauUsd.signum() <= 0) {
            throw new IllegalStateException("Invalid XAU price");
        }

        BigDecimal xagUsd = null;
        try {
            JsonNode xag = getJson("https://api.gold-api.com/price/XAG");
            xagUsd = decimalField(xag, "price");
        } catch (Exception ignored) {
            // Silver is optional if gold succeeds
        }

        BigDecimal usdInr = fetchUsdInr();
        if (usdInr == null || usdInr.signum() <= 0) {
            throw new IllegalStateException("Invalid USD/INR rate");
        }

        BigDecimal gold24 = xauUsd.multiply(usdInr).divide(TROY_OZ_GRAMS, 0, RoundingMode.HALF_UP);
        BigDecimal silver = xagUsd != null && xagUsd.signum() > 0
                ? xagUsd.multiply(usdInr).divide(TROY_OZ_GRAMS, 2, RoundingMode.HALF_UP)
                : null;

        return new MarketSnapshot(gold24, silver, xauUsd, xagUsd, usdInr, LocalDateTime.now(), "gold-api.com + open.er-api.com", null);
    }

    private BigDecimal fetchUsdInr() throws Exception {
        try {
            JsonNode fx = getJson("https://open.er-api.com/v6/latest/USD");
            BigDecimal inr = fx.path("rates").path("INR").decimalValue();
            if (inr != null && inr.signum() > 0) return inr;
        } catch (Exception ignored) {
        }
        JsonNode fx2 = getJson("https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR");
        BigDecimal inr = fx2.path("rates").path("INR").decimalValue();
        if (inr == null || inr.signum() <= 0) {
            throw new IllegalStateException("USD/INR unavailable");
        }
        return inr;
    }

    private JsonNode getJson(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() < 200 || res.statusCode() >= 300) {
            throw new IllegalStateException("HTTP " + res.statusCode() + " from " + url);
        }
        return mapper.readTree(res.body());
    }

    private static BigDecimal decimalField(JsonNode node, String field) {
        JsonNode v = node.path(field);
        return v.isNumber() ? v.decimalValue() : null;
    }
}
