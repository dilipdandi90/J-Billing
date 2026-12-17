package com.jbilling.service;

import com.jbilling.entity.Invoice;
import com.jbilling.entity.InvoiceItem;
import com.jbilling.entity.StockItem;
import com.jbilling.entity.StockMovement;
import com.jbilling.entity.StockUnit;
import com.jbilling.exception.ApiException;
import com.jbilling.repository.StockItemRepository;
import com.jbilling.repository.StockMovementRepository;
import com.jbilling.repository.StockUnitRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

/** Gold & silver stock with automatic production-level serial numbers per piece. */
@Service
public class StockService {

    private static final Set<String> METALS = Set.of("GOLD", "SILVER");
    private static final Map<String, String> PREFIX_WORDS = Map.ofEntries(
            Map.entry("ring", "RNG"),
            Map.entry("rings", "RNG"),
            Map.entry("chain", "CHN"),
            Map.entry("chains", "CHN"),
            Map.entry("necklace", "NCK"),
            Map.entry("haar", "NCK"),
            Map.entry("har", "NCK"),
            Map.entry("bangle", "BGL"),
            Map.entry("bangles", "BGL"),
            Map.entry("earring", "ERG"),
            Map.entry("earrings", "ERG"),
            Map.entry("tops", "ERG"),
            Map.entry("jhumka", "JHM"),
            Map.entry("pendant", "PDN"),
            Map.entry("locket", "PDN"),
            Map.entry("bracelet", "BRC"),
            Map.entry("mangalsutra", "MGS"),
            Map.entry("anklet", "PYL"),
            Map.entry("payal", "PYL"),
            Map.entry("nose", "NSP"),
            Map.entry("nath", "NSP"),
            Map.entry("kada", "KDA"),
            Map.entry("coin", "CON"),
            Map.entry("bar", "BAR"),
            Map.entry("choker", "CHK"),
            Map.entry("bichiya", "TRG")
    );

    private final StockItemRepository items;
    private final StockMovementRepository movements;
    private final StockUnitRepository units;
    private final ShopService shop;

    public StockService(StockItemRepository items, StockMovementRepository movements,
                        StockUnitRepository units, ShopService shop) {
        this.items = items;
        this.movements = movements;
        this.units = units;
        this.shop = shop;
    }

    public record StockInput(String name, String metal, String purity, String huid, String serialPrefix,
                             Integer pieces, BigDecimal weight, BigDecimal unitWeight, BigDecimal stoneWeight,
                             String makingType, BigDecimal makingValue, BigDecimal stoneCharges,
                             BigDecimal lowStockWeight, String notes) {
    }

    public record AdjustInput(String type, Integer pieces, BigDecimal weight, BigDecimal unitWeight,
                              BigDecimal stoneWeight, String huid, List<Long> unitIds, String note) {
    }

    public record UnitInput(BigDecimal grossWeight, BigDecimal stoneWeight, String huid,
                            String makingType, BigDecimal makingValue, BigDecimal stoneCharges, String notes) {
    }

    public record UnitView(Long id, Long stockItemId, String itemName, String metal, String purity,
                           String serialPrefix, String serialNumber, String huid,
                           BigDecimal grossWeight, BigDecimal stoneWeight, BigDecimal netWeight,
                           String makingType, BigDecimal makingValue, BigDecimal stoneCharges,
                           String status, Long invoiceId, String invoiceNumber, String customerName,
                           LocalDateTime soldAt, String notes, LocalDateTime createdAt) {
        static UnitView of(StockUnit u, StockItem s) {
            return new UnitView(
                    u.getId(), s.getId(), s.getName(), s.getMetal(), s.getPurity(),
                    u.getSerialPrefix(), u.getSerialNumber(), u.getHuid(),
                    u.getGrossWeight(), u.getStoneWeight(), u.getNetWeight(),
                    u.getMakingType() != null ? u.getMakingType() : s.getMakingType(),
                    u.getMakingValue() != null ? u.getMakingValue() : s.getMakingValue(),
                    u.getStoneCharges() != null ? u.getStoneCharges() : s.getStoneCharges(),
                    u.getStatus(), u.getInvoiceId(), u.getInvoiceNumber(), u.getCustomerName(),
                    u.getSoldAt(), u.getNotes(), u.getCreatedAt()
            );
        }
    }

    // ------------------------------------------------------------------ startup migration for legacy multi-piece stock

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void backfillLegacyStockUnits() {
        for (StockItem s : items.findByPiecesGreaterThan(0)) {
            backfillIfNeeded(s);
        }
    }

    private void backfillIfNeeded(StockItem s) {
        if (s.getPieces() == null || s.getPieces() <= 0) return;
        if (units.countByStockItemId(s.getId()) > 0) return;
        String prefix = resolvePrefix(s.getName(), s.getSerialPrefix());
        s.setSerialPrefix(prefix);
        int count = s.getPieces();
        BigDecimal totalGross = w(s.getWeight());
        List<StockUnit> created = generateUnits(s, prefix, count, totalGross, null, BigDecimal.ZERO,
                count == 1 ? s.getHuid() : null, "Auto-serialized existing stock");
        recalc(s);
        if (!created.isEmpty()) {
            String range = serialRange(created);
            record(s, "ADD", 0, BigDecimal.ZERO, null, null, "Auto-generated serials " + range);
        }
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
                        || (s.getHuid() != null && s.getHuid().toLowerCase().contains(query))
                        || (s.getSerialPrefix() != null && s.getSerialPrefix().toLowerCase().contains(query)))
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

    @Transactional
    public Map<String, Object> detail(Long userId, Long id) {
        StockItem s = get(userId, id);
        backfillIfNeeded(s);
        List<StockUnit> allUnits = units.findByStockItemIdOrderByIdAsc(id);
        int inStock = 0, sold = 0, removed = 0;
        List<UnitView> unitViews = new ArrayList<>(allUnits.size());
        for (StockUnit u : allUnits) {
            if ("IN_STOCK".equals(u.getStatus())) inStock++;
            else if ("SOLD".equals(u.getStatus())) sold++;
            else removed++;
            unitViews.add(UnitView.of(u, s));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("item", s);
        out.put("units", unitViews);
        out.put("counts", Map.of("inStock", inStock, "sold", sold, "removed", removed));
        out.put("movements", movements.findTop100ByStockItemIdOrderByIdDesc(id));
        return out;
    }

    @Transactional
    public List<UnitView> listUnits(Long userId, Long stockItemId, String status, String q) {
        StockItem s = get(userId, stockItemId);
        backfillIfNeeded(s);
        String query = q == null ? "" : q.trim().toLowerCase();
        String st = status == null ? "" : status.trim().toUpperCase();
        return units.findByStockItemIdOrderByIdAsc(stockItemId).stream()
                .filter(u -> st.isEmpty() || st.equalsIgnoreCase(u.getStatus()))
                .filter(u -> query.isEmpty()
                        || u.getSerialNumber().toLowerCase().contains(query)
                        || (u.getHuid() != null && u.getHuid().toLowerCase().contains(query))
                        || (u.getCustomerName() != null && u.getCustomerName().toLowerCase().contains(query))
                        || (u.getInvoiceNumber() != null && u.getInvoiceNumber().toLowerCase().contains(query)))
                .map(u -> UnitView.of(u, s))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UnitView> searchUnits(Long userId, String q, String status, int limit) {
        String query = q == null ? "" : q.trim();
        String st = status == null ? "IN_STOCK" : status.trim().toUpperCase();
        if ("ALL".equals(st)) st = "";
        int size = Math.max(1, Math.min(limit, 100));
        return units.searchUnits(userId, st, query, PageRequest.of(0, size)).stream()
                .map(u -> UnitView.of(u, u.getStockItem()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> previewPrefix(Long userId, String name, String prefix) {
        String resolved = resolvePrefix(name, prefix);
        long maxSeq = nzLong(units.findMaxSeq(userId, resolved));
        long nextSeq = maxSeq + 1;
        return Map.of(
                "prefix", resolved,
                "nextSeq", nextSeq,
                "sample", formatSerial(resolved, nextSeq)
        );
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
        String prefix = resolvePrefix(s.getName(), in.serialPrefix());
        s.setSerialPrefix(prefix);

        int pcs = in.pieces() == null ? 0 : Math.max(0, in.pieces());
        BigDecimal unitWt = w(in.unitWeight()).max(BigDecimal.ZERO);
        BigDecimal totalWt = w(in.weight()).max(BigDecimal.ZERO);
        if (pcs > 0 && unitWt.signum() > 0 && totalWt.signum() == 0) {
            totalWt = w(unitWt.multiply(BigDecimal.valueOf(pcs)));
        }
        if (pcs == 0 && totalWt.signum() == 0) {
            throw ApiException.bad("Enter quantity (pieces) and weight");
        }
        if (pcs > 5000) {
            throw ApiException.bad("Add at most 5,000 pieces in one batch");
        }

        s.setPieces(pcs);
        s.setSoldPieces(0);
        s.setWeight(totalWt);
        items.save(s);

        if (pcs > 0) {
            BigDecimal stoneWt = w(in.stoneWeight()).max(BigDecimal.ZERO);
            List<StockUnit> created = generateUnits(s, prefix, pcs, totalWt, unitWt, stoneWt,
                    pcs == 1 ? s.getHuid() : null, in.notes());
            recalc(s);
            String range = serialRange(created);
            record(s, "OPENING", s.getPieces(), s.getWeight(), null, null,
                    "Opening stock · Serials " + range);
        } else if (s.getWeight().signum() > 0) {
            record(s, "OPENING", 0, s.getWeight(), null, null, "Opening loose stock");
        }
        return s;
    }

    @Transactional
    public StockItem update(Long userId, Long id, StockInput in) {
        StockItem s = get(userId, id);
        fill(s, in);
        if (in.serialPrefix() != null && !in.serialPrefix().isBlank()) {
            s.setSerialPrefix(resolvePrefix(s.getName(), in.serialPrefix()));
        }
        s.setUpdatedAt(LocalDateTime.now());
        return s;
    }

    @Transactional
    public StockItem adjust(Long userId, Long id, AdjustInput in) {
        StockItem s = get(userId, id);
        backfillIfNeeded(s);
        boolean remove = "REMOVE".equalsIgnoreCase(in.type());
        long existingUnits = units.countByStockItemId(s.getId());

        if (!remove) {
            int pcs = in.pieces() == null ? 0 : Math.abs(in.pieces());
            BigDecimal unitWt = w(in.unitWeight()).abs();
            BigDecimal totalWt = w(in.weight()).abs();
            if (pcs > 0 && unitWt.signum() > 0 && totalWt.signum() == 0) {
                totalWt = w(unitWt.multiply(BigDecimal.valueOf(pcs)));
            }
            if (pcs == 0 && totalWt.signum() == 0) throw ApiException.bad("Enter pieces or weight");
            if (pcs > 5000) throw ApiException.bad("Add at most 5,000 pieces in one batch");

            if (pcs > 0) {
                String prefix = resolvePrefix(s.getName(), s.getSerialPrefix());
                s.setSerialPrefix(prefix);
                BigDecimal stoneWt = w(in.stoneWeight()).max(BigDecimal.ZERO);
                String huid = pcs == 1 && in.huid() != null && !in.huid().isBlank() ? in.huid().trim().toUpperCase() : null;
                List<StockUnit> created = generateUnits(s, prefix, pcs, totalWt, unitWt, stoneWt, huid, in.note());
                recalc(s);
                String range = serialRange(created);
                String note = (in.note() != null && !in.note().isBlank() ? in.note().trim() + " · " : "") + "Serials " + range;
                BigDecimal addedWt = created.stream().map(StockUnit::getGrossWeight).reduce(BigDecimal.ZERO, BigDecimal::add);
                record(s, "ADD", created.size(), addedWt, null, null, note);
                return s;
            } else {
                if (existingUnits > 0) {
                    throw ApiException.bad("Enter number of pieces to generate new serial numbers");
                }
                s.setWeight(w(s.getWeight().add(totalWt)).max(BigDecimal.ZERO));
                s.setUpdatedAt(LocalDateTime.now());
                record(s, "ADD", 0, totalWt, null, null, in.note());
                return s;
            }
        }

        // REMOVE path
        if (in.unitIds() != null && !in.unitIds().isEmpty()) {
            List<StockUnit> toRemove = new ArrayList<>();
            BigDecimal removedWt = BigDecimal.ZERO;
            for (Long uid : in.unitIds()) {
                StockUnit u = units.findByIdAndUserId(uid, userId)
                        .orElseThrow(() -> ApiException.notFound("Serial unit"));
                if (!u.getStockItem().getId().equals(id)) {
                    throw ApiException.bad("Serial " + u.getSerialNumber() + " does not belong to this item");
                }
                if (!"IN_STOCK".equals(u.getStatus())) {
                    throw ApiException.bad("Serial " + u.getSerialNumber() + " is not in stock");
                }
                u.setStatus("REMOVED");
                u.setUpdatedAt(LocalDateTime.now());
                if (in.note() != null && !in.note().isBlank()) u.setNotes(in.note().trim());
                removedWt = removedWt.add(u.getGrossWeight());
                toRemove.add(u);
            }
            recalc(s);
            String serials = toRemove.stream().map(StockUnit::getSerialNumber).limit(5).reduce((a, b) -> a + ", " + b).orElse("");
            if (toRemove.size() > 5) serials += " +" + (toRemove.size() - 5) + " more";
            String note = (in.note() != null && !in.note().isBlank() ? in.note().trim() + " · " : "") + "Removed " + serials;
            record(s, "REMOVE", -toRemove.size(), removedWt.negate(), null, null, note);
            return s;
        }

        int pcs = in.pieces() == null ? 0 : Math.abs(in.pieces());
        BigDecimal wt = w(in.weight()).abs();
        if (existingUnits > 0) {
            if (pcs <= 0) throw ApiException.bad("Select serial units or enter pieces to remove");
            List<StockUnit> avail = units.findByStockItemIdAndStatusOrderByIdAsc(id, "IN_STOCK");
            if (pcs > avail.size()) {
                throw ApiException.bad("Only " + avail.size() + " pcs in stock");
            }
            // Remove from the tail of available serials
            List<StockUnit> slice = avail.subList(avail.size() - pcs, avail.size());
            BigDecimal removedWt = BigDecimal.ZERO;
            for (StockUnit u : slice) {
                u.setStatus("REMOVED");
                u.setUpdatedAt(LocalDateTime.now());
                removedWt = removedWt.add(u.getGrossWeight());
            }
            recalc(s);
            String range = serialRange(slice);
            String note = (in.note() != null && !in.note().isBlank() ? in.note().trim() + " · " : "") + "Removed " + range;
            record(s, "REMOVE", -pcs, removedWt.negate(), null, null, note);
            return s;
        }

        if (pcs == 0 && wt.signum() == 0) throw ApiException.bad("Enter pieces or weight");
        if (wt.compareTo(s.getWeight()) > 0) {
            throw ApiException.bad("Only " + s.getWeight() + " g in stock");
        }
        s.setPieces(Math.max(0, s.getPieces() - pcs));
        s.setWeight(w(s.getWeight().subtract(wt)).max(BigDecimal.ZERO));
        s.setUpdatedAt(LocalDateTime.now());
        record(s, "REMOVE", -pcs, wt.negate(), null, null, in.note());
        return s;
    }

    @Transactional
    public UnitView updateUnit(Long userId, Long unitId, UnitInput in) {
        StockUnit u = units.findByIdAndUserId(unitId, userId)
                .orElseThrow(() -> ApiException.notFound("Serial unit"));
        if (!"IN_STOCK".equals(u.getStatus())) {
            throw ApiException.bad("Only in-stock serial units can be edited");
        }
        StockItem s = u.getStockItem();
        BigDecimal oldGross = w(u.getGrossWeight());
        BigDecimal newGross = in.grossWeight() != null ? w(in.grossWeight()).max(BigDecimal.ZERO) : oldGross;
        BigDecimal newStone = in.stoneWeight() != null ? w(in.stoneWeight()).max(BigDecimal.ZERO) : w(u.getStoneWeight());
        if (newGross.signum() <= 0) {
            throw ApiException.bad("Weight must be greater than zero");
        }
        u.setGrossWeight(newGross);
        u.setStoneWeight(newStone);
        u.setNetWeight(w(newGross.subtract(newStone).max(BigDecimal.ZERO)));
        u.setHuid(in.huid() == null || in.huid().isBlank() ? null : in.huid().trim().toUpperCase());
        u.setMakingType(in.makingType() == null || in.makingType().isBlank() ? null : in.makingType().trim().toUpperCase());
        u.setMakingValue(in.makingValue() != null && in.makingValue().signum() >= 0 ? in.makingValue() : null);
        u.setStoneCharges(in.stoneCharges() != null && in.stoneCharges().signum() >= 0 ? in.stoneCharges() : null);
        u.setNotes(in.notes() == null || in.notes().isBlank() ? null : in.notes().trim());
        u.setUpdatedAt(LocalDateTime.now());

        recalc(s);
        BigDecimal delta = newGross.subtract(oldGross);
        if (delta.signum() != 0) {
            record(s, delta.signum() > 0 ? "ADD" : "REMOVE", 0, delta, null, null,
                    "Updated weight of " + u.getSerialNumber());
        }
        return UnitView.of(u, s);
    }

    @Transactional
    public Map<String, Object> removeUnit(Long userId, Long unitId, String note) {
        StockUnit u = units.findByIdAndUserId(unitId, userId)
                .orElseThrow(() -> ApiException.notFound("Serial unit"));
        StockItem s = u.getStockItem();
        adjust(userId, s.getId(), new AdjustInput("REMOVE", null, null, null, null, null, List.of(unitId), note));
        return Map.of("message", "Serial " + u.getSerialNumber() + " removed");
    }

    @Transactional
    public void delete(Long userId, Long id) {
        StockItem s = get(userId, id);
        units.deleteByStockItemId(s.getId());
        movements.deleteByStockItemId(s.getId());
        items.delete(s);
    }

    // ------------------------------------------------------------------ billing hooks

    /** Reduce stock (and mark exact serial units SOLD) for every bill item picked from stock. */
    @Transactional
    public void applySale(Long userId, Invoice inv) {
        Set<Long> seenUnits = new HashSet<>();
        Map<Long, BigDecimal> looseNeed = new LinkedHashMap<>();
        Map<Long, Integer> loosePcs = new HashMap<>();

        for (InvoiceItem it : inv.getItems()) {
            if (it.getStockUnitId() != null) {
                if (!seenUnits.add(it.getStockUnitId())) {
                    throw ApiException.bad("Duplicate serial number on the same bill");
                }
                StockUnit u = units.findByIdAndUserId(it.getStockUnitId(), userId)
                        .orElseThrow(() -> ApiException.bad("A selected serial item no longer exists. Pick the item again."));
                if (!"IN_STOCK".equals(u.getStatus())) {
                    throw ApiException.bad("Serial " + u.getSerialNumber() + " is already " + u.getStatus().toLowerCase()
                            + (u.getInvoiceNumber() != null ? " (" + u.getInvoiceNumber() + ")" : ""));
                }
                StockItem s = u.getStockItem();
                u.setStatus("SOLD");
                u.setInvoiceId(inv.getId());
                u.setInvoiceNumber(inv.getInvoiceNumber());
                u.setCustomerName(inv.getCustomerName());
                u.setSoldAt(LocalDateTime.now());
                u.setUpdatedAt(LocalDateTime.now());

                it.setStockItemId(s.getId());
                it.setSerialNumber(u.getSerialNumber());
                it.setPieces(1);
                // Recalc before recording movement so balance reflects this sale accurately
                recalc(s);
                record(s, "SALE", -1, u.getGrossWeight().negate(), inv.getId(), inv.getInvoiceNumber(),
                        "S/N " + u.getSerialNumber() + " · Sold to " + inv.getCustomerName());
            } else if (it.getStockItemId() != null) {
                StockItem s = items.findByIdAndUserId(it.getStockItemId(), userId)
                        .orElseThrow(() -> ApiException.bad("A stock item on this bill no longer exists. Pick the item again."));
                if (units.countByStockItemId(s.getId()) > 0) {
                    // Legacy/API caller sent stockItemId without stockUnitId: auto-allocate next IN_STOCK unit(s)
                    int count = it.getPieces() == null || it.getPieces() < 1 ? 1 : it.getPieces();
                    List<StockUnit> avail = units.findByStockItemIdAndStatusOrderByIdAsc(s.getId(), "IN_STOCK");
                    if (avail.size() < count) {
                        throw ApiException.bad("Not enough stock for \"" + s.getName() + "\": only " + avail.size() + " pcs left");
                    }
                    if (count == 1) {
                        StockUnit u = avail.get(0);
                        u.setStatus("SOLD");
                        u.setInvoiceId(inv.getId());
                        u.setInvoiceNumber(inv.getInvoiceNumber());
                        u.setCustomerName(inv.getCustomerName());
                        u.setSoldAt(LocalDateTime.now());
                        u.setUpdatedAt(LocalDateTime.now());
                        it.setStockUnitId(u.getId());
                        it.setSerialNumber(u.getSerialNumber());
                        recalc(s);
                        record(s, "SALE", -1, u.getGrossWeight().negate(), inv.getId(), inv.getInvoiceNumber(),
                                "S/N " + u.getSerialNumber() + " · Sold to " + inv.getCustomerName());
                    } else {
                        List<StockUnit> picked = avail.subList(0, count);
                        BigDecimal wt = BigDecimal.ZERO;
                        for (StockUnit u : picked) {
                            u.setStatus("SOLD");
                            u.setInvoiceId(inv.getId());
                            u.setInvoiceNumber(inv.getInvoiceNumber());
                            u.setCustomerName(inv.getCustomerName());
                            u.setSoldAt(LocalDateTime.now());
                            u.setUpdatedAt(LocalDateTime.now());
                            wt = wt.add(u.getGrossWeight());
                        }
                        it.setSerialNumber(serialRange(picked));
                        recalc(s);
                        record(s, "SALE", -count, wt.negate(), inv.getId(), inv.getInvoiceNumber(),
                                "S/N " + serialRange(picked) + " · Sold to " + inv.getCustomerName());
                    }
                } else {
                    looseNeed.merge(it.getStockItemId(), w(it.getGrossWeight()), BigDecimal::add);
                    loosePcs.merge(it.getStockItemId(), it.getPieces() == null ? 1 : it.getPieces(), Integer::sum);
                }
            }
        }

        for (Map.Entry<Long, BigDecimal> e : looseNeed.entrySet()) {
            StockItem s = items.findByIdAndUserId(e.getKey(), userId)
                    .orElseThrow(() -> ApiException.bad("A stock item on this bill no longer exists. Pick the item again."));
            BigDecimal wt = e.getValue();
            if (wt.compareTo(s.getWeight()) > 0) {
                throw ApiException.bad("Not enough stock for \"" + s.getName() + "\": only "
                        + s.getWeight().setScale(3, RoundingMode.HALF_UP) + " g left");
            }
            int p = loosePcs.get(e.getKey());
            s.setPieces(Math.max(0, s.getPieces() - p));
            s.setSoldPieces((s.getSoldPieces() == null ? 0 : s.getSoldPieces()) + p);
            s.setWeight(w(s.getWeight().subtract(wt)));
            s.setUpdatedAt(LocalDateTime.now());
            record(s, "SALE", -p, wt.negate(), inv.getId(), inv.getInvoiceNumber(), "Sold to " + inv.getCustomerName());
        }
    }

    /** Put stock (and exact serial units) back when a bill is edited or deleted. */
    @Transactional
    public void reverseSale(Long userId, Invoice inv, String why) {
        for (InvoiceItem it : inv.getItems()) {
            if (it.getStockUnitId() != null) {
                units.findByIdAndUserId(it.getStockUnitId(), userId).ifPresent(u -> {
                    if ("SOLD".equals(u.getStatus())) {
                        u.setStatus("IN_STOCK");
                        u.setInvoiceId(null);
                        u.setInvoiceNumber(null);
                        u.setCustomerName(null);
                        u.setSoldAt(null);
                        u.setUpdatedAt(LocalDateTime.now());
                        StockItem s = u.getStockItem();
                        recalc(s);
                        record(s, "RETURN", 1, u.getGrossWeight(), inv.getId(), inv.getInvoiceNumber(),
                                "S/N " + u.getSerialNumber() + " · " + why);
                    }
                });
            } else if (it.getStockItemId() != null) {
                items.findByIdAndUserId(it.getStockItemId(), userId).ifPresent(s -> {
                    if (units.countByStockItemId(s.getId()) > 0) {
                        // Restore any units sold under this invoice for this stock item
                        List<StockUnit> soldUnits = units.findByStockItemIdAndStatusOrderByIdAsc(s.getId(), "SOLD").stream()
                                .filter(u -> Objects.equals(u.getInvoiceId(), inv.getId()))
                                .toList();
                        if (!soldUnits.isEmpty()) {
                            BigDecimal wt = BigDecimal.ZERO;
                            for (StockUnit u : soldUnits) {
                                u.setStatus("IN_STOCK");
                                u.setInvoiceId(null);
                                u.setInvoiceNumber(null);
                                u.setCustomerName(null);
                                u.setSoldAt(null);
                                u.setUpdatedAt(LocalDateTime.now());
                                wt = wt.add(u.getGrossWeight());
                            }
                            recalc(s);
                            record(s, "RETURN", soldUnits.size(), wt, inv.getId(), inv.getInvoiceNumber(),
                                    "S/N " + serialRange(soldUnits) + " · " + why);
                            return;
                        }
                    }
                    int p = it.getPieces() == null ? 1 : it.getPieces();
                    BigDecimal wt = w(it.getGrossWeight());
                    s.setPieces(s.getPieces() + p);
                    s.setSoldPieces(Math.max(0, (s.getSoldPieces() == null ? 0 : s.getSoldPieces()) - p));
                    s.setWeight(w(s.getWeight().add(wt)));
                    s.setUpdatedAt(LocalDateTime.now());
                    record(s, "RETURN", p, wt, inv.getId(), inv.getInvoiceNumber(), why);
                });
            }
        }
    }

    // ------------------------------------------------------------------ serial & weight helpers

    private List<StockUnit> generateUnits(StockItem s, String prefix, int count, BigDecimal totalGross,
                                          BigDecimal unitGross, BigDecimal stonePerUnit, String singleHuid, String note) {
        Long userId = s.getUser().getId();
        long seq = nzLong(units.findMaxSeq(userId, prefix));

        // Determine per-unit gross weights in milligrams so total weight sums cleanly with zero rounding loss
        long[] mgPerUnit = new long[count];
        if (unitGross != null && unitGross.signum() > 0) {
            long each = w(unitGross).movePointRight(3).longValueExact();
            Arrays.fill(mgPerUnit, each);
        } else if (totalGross != null && totalGross.signum() > 0) {
            long totalMg = w(totalGross).movePointRight(3).longValueExact();
            long base = totalMg / count;
            long rem = totalMg % count;
            for (int i = 0; i < count; i++) {
                mgPerUnit[i] = base + (i < rem ? 1 : 0);
            }
        }

        BigDecimal stone = w(stonePerUnit).max(BigDecimal.ZERO);
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        LocalDateTime now = LocalDateTime.now();
        List<StockUnit> created = new ArrayList<>(count);

        for (int i = 0; i < count; i++) {
            String serial;
            do {
                seq++;
                serial = formatSerial(prefix, seq);
            } while (units.existsByUserIdAndSerialNumberIgnoreCase(userId, serial));

            BigDecimal gross = BigDecimal.valueOf(mgPerUnit[i], 3);
            BigDecimal net = w(gross.subtract(stone).max(BigDecimal.ZERO));

            StockUnit u = new StockUnit();
            u.setUser(s.getUser());
            u.setStockItem(s);
            u.setSerialPrefix(prefix);
            u.setSerialSeq(seq);
            u.setSerialNumber(serial);
            u.setHuid(singleHuid);
            u.setGrossWeight(gross);
            u.setStoneWeight(stone);
            u.setNetWeight(net);
            u.setMakingType(s.getMakingType());
            u.setMakingValue(s.getMakingValue());
            u.setStoneCharges(s.getStoneCharges());
            u.setStatus("IN_STOCK");
            u.setNotes(cleanNote);
            u.setCreatedAt(now);
            u.setUpdatedAt(now);
            created.add(u);
        }
        units.saveAll(created);
        return created;
    }

    private void recalc(StockItem s) {
        List<StockUnit> all = units.findByStockItemIdOrderByIdAsc(s.getId());
        int inStock = 0, sold = 0;
        BigDecimal wt = BigDecimal.ZERO;
        for (StockUnit u : all) {
            if ("IN_STOCK".equals(u.getStatus())) {
                inStock++;
                wt = wt.add(w(u.getGrossWeight()));
            } else if ("SOLD".equals(u.getStatus())) {
                sold++;
            }
        }
        s.setPieces(inStock);
        s.setSoldPieces(sold);
        s.setWeight(w(wt));
        s.setUpdatedAt(LocalDateTime.now());
    }

    static String resolvePrefix(String name, String customPrefix) {
        if (customPrefix != null && !customPrefix.isBlank()) {
            String clean = customPrefix.trim().toUpperCase().replaceAll("[^A-Z0-9]", "");
            if (!clean.isEmpty()) return clean.substring(0, Math.min(clean.length(), 10));
        }
        if (name != null && !name.isBlank()) {
            String[] words = name.trim().toLowerCase().split("[^a-z0-9]+");
            for (int i = words.length - 1; i >= 0; i--) {
                String match = PREFIX_WORDS.get(words[i]);
                if (match != null) return match;
            }
            String alpha = name.trim().toUpperCase().replaceAll("[^A-Z0-9]", "");
            if (alpha.length() >= 3) return alpha.substring(0, 3);
            if (!alpha.isEmpty()) return alpha;
        }
        return "STK";
    }

    static String formatSerial(String prefix, long seq) {
        return prefix + "-" + String.format("%04d", seq);
    }

    private static String serialRange(List<StockUnit> list) {
        if (list.isEmpty()) return "";
        if (list.size() == 1) return list.get(0).getSerialNumber();
        return list.get(0).getSerialNumber() + " to " + list.get(list.size() - 1).getSerialNumber();
    }

    private void fill(StockItem s, StockInput in) {
        if (in.name() == null || in.name().isBlank()) throw ApiException.bad("Enter the item name");
        String metal = in.metal() == null ? "GOLD" : in.metal().trim().toUpperCase();
        if (!METALS.contains(metal)) throw ApiException.bad("Stock can be Gold or Silver only");
        s.setName(in.name().trim());
        s.setMetal(metal);
        s.setPurity(in.purity() == null || in.purity().isBlank() ? ("GOLD".equals(metal) ? "22K" : "999") : in.purity().trim());
        s.setHuid(in.huid() == null || in.huid().isBlank() ? null : in.huid().trim().toUpperCase());
        s.setMakingType(in.makingType() == null || in.makingType().isBlank() ? null : in.makingType().trim().toUpperCase());
        s.setMakingValue(in.makingValue() != null && in.makingValue().signum() >= 0 ? in.makingValue() : null);
        s.setStoneCharges(in.stoneCharges() != null && in.stoneCharges().signum() >= 0 ? in.stoneCharges() : null);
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

    private static long nzLong(Long v) {
        return v == null ? 0L : v;
    }
}
