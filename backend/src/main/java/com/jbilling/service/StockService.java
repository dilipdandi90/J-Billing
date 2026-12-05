package com.jbilling.service;

import com.jbilling.entity.Invoice;
import com.jbilling.entity.InvoiceItem;
import com.jbilling.entity.StockItem;
import com.jbilling.entity.StockMovement;
import com.jbilling.exception.ApiException;
import com.jbilling.repository.StockItemRepository;
import com.jbilling.repository.StockMovementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

/** Gold & silver stock: owner-named lines, reduced automatically when billed. */
@Service
public class StockService {

    private static final Set<String> METALS = Set.of("GOLD", "SILVER");

    private final StockItemRepository items;
    private final StockMovementRepository movements;
    private final ShopService shop;

    public StockService(StockItemRepository items, StockMovementRepository movements, ShopService shop) {
        this.items = items;
        this.movements = movements;
        this.shop = shop;
    }

    public record StockInput(String name, String metal, String purity, String huid, Integer pieces,
                             BigDecimal weight, BigDecimal lowStockWeight, String notes) {
    }

    public record AdjustInput(String type, Integer pieces, BigDecimal weight, String note) {
    }

    // ------------------------------------------------------------------ queries

    @Transactional(readOnly = true)
    public List<StockItem> list(Long userId, String q, String metal) {
        String query = q == null ? "" : q.trim().toLowerCase();
        return items.findByUserIdOrderByMetalAscNameAsc(userId).stream()
                .filter(s -> metal == null || metal.isBlank() || metal.equalsIgnoreCase(s.getMetal()))
                .filter(s -> query.isEmpty()
                        || s.getName().toLowerCase().contains(query)
                        || (s.getPurity() != null && s.getPurity().toLowerCase().contains(query))
                        || (s.getHuid() != null && s.getHuid().toLowerCase().contains(query)))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(Long userId) {
        BigDecimal goldW = BigDecimal.ZERO, silverW = BigDecimal.ZERO;
        int goldP = 0, silverP = 0, low = 0, count = 0;
        for (StockItem s : items.findByUserIdOrderByMetalAscNameAsc(userId)) {
            count++;
            if (s.isLowStock()) low++;
            if ("SILVER".equals(s.getMetal())) {
                silverW = silverW.add(s.getWeight());
                silverP += s.getPieces();
            } else {
                goldW = goldW.add(s.getWeight());
                goldP += s.getPieces();
            }
        }
        Map<String, Object> m = new HashMap<>();
        m.put("items", count);
        m.put("goldWeight", goldW);
        m.put("goldPieces", goldP);
        m.put("silverWeight", silverW);
        m.put("silverPieces", silverP);
        m.put("lowStock", low);
        return m;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(Long userId, Long id) {
        StockItem s = get(userId, id);
        return Map.of("item", s, "movements", movements.findTop100ByStockItemIdOrderByIdDesc(id));
    }

    private StockItem get(Long userId, Long id) {
        return items.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Stock item"));
    }

    // ------------------------------------------------------------------ owner actions

    @Transactional
    public StockItem create(Long userId, StockInput in) {
        StockItem s = new StockItem();
        s.setUser(shop.user(userId));
        fill(s, in);
        s.setPieces(Math.max(0, in.pieces() == null ? 0 : in.pieces()));
        s.setWeight(w(in.weight()).max(BigDecimal.ZERO));
        items.save(s);
        if (s.getPieces() > 0 || s.getWeight().signum() > 0) {
            record(s, "OPENING", s.getPieces(), s.getWeight(), null, null, "Opening stock");
        }
        return s;
    }

    @Transactional
    public StockItem update(Long userId, Long id, StockInput in) {
        StockItem s = get(userId, id);
        fill(s, in);
        s.setUpdatedAt(LocalDateTime.now());
        return s;
    }

    @Transactional
    public StockItem adjust(Long userId, Long id, AdjustInput in) {
        StockItem s = get(userId, id);
        int pcs = in.pieces() == null ? 0 : Math.abs(in.pieces());
        BigDecimal wt = w(in.weight()).abs();
        if (pcs == 0 && wt.signum() == 0) throw ApiException.bad("Enter pieces or weight");
        boolean remove = "REMOVE".equalsIgnoreCase(in.type());
        if (remove && wt.compareTo(s.getWeight()) > 0) {
            throw ApiException.bad("Only " + s.getWeight() + " g in stock");
        }
        int dp = remove ? -pcs : pcs;
        BigDecimal dw = remove ? wt.negate() : wt;
        s.setPieces(Math.max(0, s.getPieces() + dp));
        s.setWeight(w(s.getWeight().add(dw)).max(BigDecimal.ZERO));
        s.setUpdatedAt(LocalDateTime.now());
        record(s, remove ? "REMOVE" : "ADD", dp, dw, null, null, in.note());
        return s;
    }

    @Transactional
    public void delete(Long userId, Long id) {
        StockItem s = get(userId, id);
        movements.deleteByStockItemId(s.getId());
        items.delete(s);
    }

    // ------------------------------------------------------------------ billing hooks

    /** Reduce stock for every bill item that was picked from stock. */
    @Transactional
    public void applySale(Long userId, Invoice inv) {
        // Total per stock line first, so two items from the same line are checked together
        Map<Long, BigDecimal> need = new LinkedHashMap<>();
        Map<Long, Integer> pcs = new HashMap<>();
        for (InvoiceItem it : inv.getItems()) {
            if (it.getStockItemId() == null) continue;
            need.merge(it.getStockItemId(), w(it.getGrossWeight()), BigDecimal::add);
            pcs.merge(it.getStockItemId(), it.getPieces() == null ? 1 : it.getPieces(), Integer::sum);
        }
        for (Map.Entry<Long, BigDecimal> e : need.entrySet()) {
            StockItem s = items.findByIdAndUserId(e.getKey(), userId)
                    .orElseThrow(() -> ApiException.bad("A stock item on this bill no longer exists. Pick the item again."));
            BigDecimal wt = e.getValue();
            if (wt.compareTo(s.getWeight()) > 0) {
                throw ApiException.bad("Not enough stock for \"" + s.getName() + "\": only "
                        + s.getWeight().setScale(3, RoundingMode.HALF_UP) + " g left");
            }
            int p = pcs.get(e.getKey());
            s.setPieces(Math.max(0, s.getPieces() - p));
            s.setWeight(w(s.getWeight().subtract(wt)));
            s.setUpdatedAt(LocalDateTime.now());
            record(s, "SALE", -p, wt.negate(), inv.getId(), inv.getInvoiceNumber(), "Sold to " + inv.getCustomerName());
        }
    }

    /** Put stock back for a bill that is being edited or deleted. */
    @Transactional
    public void reverseSale(Long userId, Invoice inv, String why) {
        for (InvoiceItem it : inv.getItems()) {
            if (it.getStockItemId() == null) continue;
            items.findByIdAndUserId(it.getStockItemId(), userId).ifPresent(s -> {
                int p = it.getPieces() == null ? 1 : it.getPieces();
                BigDecimal wt = w(it.getGrossWeight());
                s.setPieces(s.getPieces() + p);
                s.setWeight(w(s.getWeight().add(wt)));
                s.setUpdatedAt(LocalDateTime.now());
                record(s, "RETURN", p, wt, inv.getId(), inv.getInvoiceNumber(), why);
            });
        }
    }

    // ------------------------------------------------------------------ helpers

    private void fill(StockItem s, StockInput in) {
        if (in.name() == null || in.name().isBlank()) throw ApiException.bad("Enter the item name");
        String metal = in.metal() == null ? "GOLD" : in.metal().trim().toUpperCase();
        if (!METALS.contains(metal)) throw ApiException.bad("Stock can be Gold or Silver only");
        s.setName(in.name().trim());
        s.setMetal(metal);
        s.setPurity(in.purity() == null || in.purity().isBlank() ? ("GOLD".equals(metal) ? "22K" : "999") : in.purity().trim());
        s.setHuid(in.huid() == null || in.huid().isBlank() ? null : in.huid().trim().toUpperCase());
        s.setLowStockWeight(w(in.lowStockWeight()).max(BigDecimal.ZERO));
        s.setNotes(in.notes());
    }

    private void record(StockItem s, String type, int pieces, BigDecimal weight, Long invoiceId, String ref, String note) {
        StockMovement m = new StockMovement();
        m.setStockItem(s);
        m.setType(type);
        m.setPieces(pieces);
        m.setWeight(w(weight));
        m.setBalancePieces(s.getPieces());
        m.setBalanceWeight(s.getWeight());
        m.setInvoiceId(invoiceId);
        m.setReference(ref);
        m.setNote(note == null || note.isBlank() ? null : note.trim());
        movements.save(m);
    }

    private static BigDecimal w(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(3, RoundingMode.HALF_UP);
    }
}
