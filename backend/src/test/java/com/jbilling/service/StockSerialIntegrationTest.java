package com.jbilling.service;

import com.jbilling.dto.InvoiceDtos.InvoiceRequest;
import com.jbilling.dto.InvoiceDtos.ItemInput;
import com.jbilling.entity.Invoice;
import com.jbilling.entity.StockItem;
import com.jbilling.entity.User;
import com.jbilling.exception.ApiException;
import com.jbilling.repository.BillingSettingsRepository;
import com.jbilling.repository.StockItemRepository;
import com.jbilling.repository.StockUnitRepository;
import com.jbilling.repository.UserRepository;
import com.jbilling.entity.BillingSettings;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:jbillingtest;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional
class StockSerialIntegrationTest {

    @Autowired private StockService stock;
    @Autowired private InvoiceService invoices;
    @Autowired private UserRepository users;
    @Autowired private BillingSettingsRepository settingsRepo;
    @Autowired private StockItemRepository stockItems;
    @Autowired private StockUnitRepository stockUnits;

    private User createShopUser(String mobile) {
        User u = new User();
        u.setOwnerName("Test Jeweller");
        u.setEmail(mobile + "@test.local");
        u.setMobile(mobile);
        u.setPassword("hashed");
        users.save(u);
        BillingSettings s = new BillingSettings();
        s.setUser(u);
        settingsRepo.save(s);
        return u;
    }

    @Test
    void autoGenerates100SerialUnitsAndTracksPerUnitBillingLifecycle() {
        User u = createShopUser("9990001111");

        // 1. Add 100 rings @ 4.500 g each
        StockItem ring = stock.create(u.getId(), new StockService.StockInput(
                "Ring", "GOLD", "22K", null, null,
                100, null, new BigDecimal("4.500"), BigDecimal.ZERO,
                null, null, null,
                new BigDecimal("20"), "Counter tray 1"
        ));

        assertEquals("RNG", ring.getSerialPrefix());
        assertEquals(100, ring.getPieces());
        assertEquals(0, ring.getSoldPieces());
        assertEquals(0, new BigDecimal("450.000").compareTo(ring.getWeight()));

        List<StockService.UnitView> units = stock.listUnits(u.getId(), ring.getId(), "IN_STOCK", null);
        assertEquals(100, units.size());
        assertEquals("RNG-0001", units.get(0).serialNumber());
        assertEquals("RNG-0100", units.get(99).serialNumber());

        // 2. Creating another item with same prefix continues globally from RNG-0101
        StockItem gentsRing = stock.create(u.getId(), new StockService.StockInput(
                "18K Gents Ring", "GOLD", "18K", null, "RNG",
                5, new BigDecimal("30.000"), null, BigDecimal.ZERO,
                null, null, null,
                BigDecimal.ZERO, null
        ));
        List<StockService.UnitView> gentsUnits = stock.listUnits(u.getId(), gentsRing.getId(), "IN_STOCK", null);
        assertEquals("RNG-0101", gentsUnits.get(0).serialNumber());
        assertEquals("RNG-0105", gentsUnits.get(4).serialNumber());

        // 3. Edit a single serial unit weight & HUID
        StockService.UnitView unit42 = units.get(41); // RNG-0042
        assertEquals("RNG-0042", unit42.serialNumber());
        StockService.UnitView updated42 = stock.updateUnit(u.getId(), unit42.id(),
                new StockService.UnitInput(new BigDecimal("4.650"), new BigDecimal("0.150"), "AB12CD", null, null, null, "Size 14"));
        assertEquals("AB12CD", updated42.huid());
        assertEquals(0, new BigDecimal("4.500").compareTo(updated42.netWeight()));
        assertEquals(0, new BigDecimal("450.150").compareTo(stockItems.findById(ring.getId()).orElseThrow().getWeight()));

        // 4. Sell ONLY RNG-0042 on a bill (1 piece, NOT 100 rings!)
        InvoiceRequest billReq = new InvoiceRequest(
                null, null,
                List.of(new ItemInput(
                        "Ring", "GOLD", "22K", "7113", "AB12CD", 1,
                        new BigDecimal("4.650"), new BigDecimal("0.150"), new BigDecimal("4.500"),
                        new BigDecimal("7150"), "PERCENT", new BigDecimal("12"),
                        BigDecimal.ZERO, new BigDecimal("45"),
                        ring.getId(), unit42.id(), "RNG-0042"
                )),
                List.of(), BigDecimal.ZERO, "CGST_SGST", "CASH", null, null, null
        );
        Invoice inv = invoices.create(u.getId(), billReq);
        assertEquals(1, inv.getItems().size());
        assertEquals(1, inv.getItems().get(0).getPieces());
        assertEquals("RNG-0042", inv.getItems().get(0).getSerialNumber());

        StockItem afterSale = stockItems.findById(ring.getId()).orElseThrow();
        assertEquals(99, afterSale.getPieces());
        assertEquals(1, afterSale.getSoldPieces());
        assertEquals(0, new BigDecimal("445.500").compareTo(afterSale.getWeight()));

        // 5. Selling RNG-0042 again must fail
        assertThrows(ApiException.class, () -> invoices.create(u.getId(), billReq));

        // 6. Deleting the invoice restores RNG-0042 back to IN_STOCK
        invoices.delete(u.getId(), inv.getId());
        StockItem afterDelete = stockItems.findById(ring.getId()).orElseThrow();
        assertEquals(100, afterDelete.getPieces());
        assertEquals(0, afterDelete.getSoldPieces());
        assertEquals(0, new BigDecimal("450.150").compareTo(afterDelete.getWeight()));
        assertEquals("IN_STOCK", stockUnits.findById(unit42.id()).orElseThrow().getStatus());
    }

    @Test
    void legacyUnserializedStockIsAutomaticallyBackfilled() {
        User u = createShopUser("9990002222");
        StockItem legacy = new StockItem();
        legacy.setUser(u);
        legacy.setName("Bangle");
        legacy.setMetal("GOLD");
        legacy.setPurity("22K");
        legacy.setPieces(4);
        legacy.setWeight(new BigDecimal("40.000"));
        stockItems.save(legacy);

        List<StockService.UnitView> generated = stock.listUnits(u.getId(), legacy.getId(), "IN_STOCK", null);
        assertEquals(4, generated.size());
        assertEquals("BGL-0001", generated.get(0).serialNumber());
        assertEquals("BGL-0004", generated.get(3).serialNumber());
        assertEquals(0, new BigDecimal("10.000").compareTo(generated.get(0).grossWeight()));
    }
}
