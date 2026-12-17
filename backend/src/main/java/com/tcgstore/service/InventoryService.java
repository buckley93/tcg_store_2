package com.tcgstore.service;

import com.tcgstore.dto.InventoryDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.CardInventory;
import com.tcgstore.repository.CardInventoryRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {
    private static final String AUTO = "auto";
    private final CardInventoryRepository repo;
    private final PriceTrackerService prices;

    public InventoryService(CardInventoryRepository repo, PriceTrackerService prices) { this.repo = repo; this.prices = prices; }

    /** Browse/search by name or set. set (optional) narrows to one exact set. */
    public List<InventoryDto.View> list(String q, String set, boolean inStockOnly) {
        return repo.search(q == null ? "" : q.trim(), set == null ? "" : set.trim(), inStockOnly)
                .stream().map(InventoryService::toView).toList();
    }

    /** Sets that have something in stock, for the shop's set filter. */
    public List<InventoryDto.SetCount> sets() {
        return repo.countInStockBySet().stream().map(o -> new InventoryDto.SetCount((String) o[0], (Long) o[1])).toList();
    }

    /** Current stock (variant "auto" rows) for a batch of printings, keyed by TCGplayer id. */
    public java.util.Map<String, java.util.Map<String, com.tcgstore.dto.CatalogDto.StockCell>> stockFor(Collection<String> tcgPlayerIds) {
        java.util.Map<String, java.util.Map<String, com.tcgstore.dto.CatalogDto.StockCell>> out = new java.util.HashMap<>();
        if (tcgPlayerIds.isEmpty()) return out;
        for (CardInventory c : repo.findByTcgPlayerIdInAndVariant(tcgPlayerIds, AUTO)) {
            out.computeIfAbsent(c.getTcgPlayerId(), k -> new java.util.HashMap<>())
               .put(c.getCondition().name(), new com.tcgstore.dto.CatalogDto.StockCell(c.getId(), c.getQuantity()));
        }
        return out;
    }

    /**
     * Add (+n) or remove (-n) copies of one condition of a printing. The first time you add a condition the row is
     * created (name/set/image from the search result, price from the price provider). Stock never goes below zero.
     */
    @Transactional
    public InventoryDto.View adjust(InventoryDto.Adjust r) {
        if (r.delta() == 0) throw new ApiException(HttpStatus.BAD_REQUEST, "Nothing to add or remove");
        Optional<CardInventory> existing = repo.lockByKey(r.tcgPlayerId(), AUTO, r.condition());
        if (existing.isPresent()) {
            CardInventory c = existing.get();
            c.setQuantity(Math.max(0, c.getQuantity() + r.delta()));
            if (r.price() != null) { c.setPrice(r.price()); c.setPriceLocked(true); }
            return toView(c);
        }
        if (r.delta() < 0) throw new ApiException(HttpStatus.CONFLICT, "You don't have any of those to remove");

        CardInventory c = new CardInventory();
        c.setTcgPlayerId(r.tcgPlayerId()); c.setVariant(AUTO); c.setCondition(r.condition()); c.setQuantity(r.delta());
        if (r.name() != null && !r.name().isBlank()) {
            c.setName(r.name()); c.setSetName(r.setName()); c.setCardNumber(r.cardNumber()); c.setImageUrl(r.imageUrl());
        } else {
            PriceTrackerService.CardMeta meta = prices.fetchMeta(r.tcgPlayerId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TCGplayer product id not found by the price provider"));
            c.setName(meta.name()); c.setSetName(meta.setName()); c.setCardNumber(meta.number()); c.setImageUrl(meta.imageUrl());
        }
        if (r.price() != null) { c.setPrice(r.price()); c.setPriceLocked(true); }
        else {
            c.setPrice(prices.priceFor(r.tcgPlayerId(), AUTO, r.condition())
                    .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                            "No " + r.condition() + " price is available for this card yet. Enter a price manually.")));
            c.setPriceUpdatedAt(Instant.now());
        }
        return toView(repo.save(c));
    }

    /** +1 / -1 on a row you can already see in the inventory table. */
    @Transactional
    public InventoryDto.View adjustById(Long id, int delta) {
        CardInventory c = repo.lockById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Card not found"));
        c.setQuantity(Math.max(0, c.getQuantity() + delta));
        return toView(c);
    }

    /** Add by TCGplayer id (advanced). Adding a card/condition you already stock adds to its quantity. */
    @Transactional
    public InventoryDto.View create(InventoryDto.Create r) {
        String variant = r.variant() == null || r.variant().isBlank() ? AUTO : r.variant();
        Optional<CardInventory> existing = repo.findByTcgPlayerIdAndVariantAndCondition(r.tcgPlayerId(), variant, r.condition());
        if (existing.isPresent()) {
            CardInventory c = existing.get();
            c.setQuantity(c.getQuantity() + r.quantity());
            if (r.price() != null) { c.setPrice(r.price()); c.setPriceLocked(true); }
            return toView(c);
        }
        PriceTrackerService.CardMeta meta = prices.fetchMeta(r.tcgPlayerId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TCGplayer product id not found by the price provider"));
        CardInventory c = new CardInventory();
        c.setTcgPlayerId(meta.tcgPlayerId()); c.setName(meta.name()); c.setSetName(meta.setName());
        c.setCardNumber(meta.number()); c.setImageUrl(meta.imageUrl());
        c.setVariant(variant); c.setCondition(r.condition()); c.setQuantity(r.quantity());
        if (r.price() != null) { c.setPrice(r.price()); c.setPriceLocked(true); }
        else {
            c.setPrice(prices.priceFor(r.tcgPlayerId(), variant, r.condition())
                    .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                            "No " + r.condition() + " price is available for this card yet. Enter a price manually.")));
            c.setPriceUpdatedAt(Instant.now());
        }
        return toView(repo.save(c));
    }

    @Transactional
    public InventoryDto.View update(Long id, InventoryDto.Update r) {
        CardInventory c = repo.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Card not found"));
        if (r.quantity() != null) c.setQuantity(r.quantity());
        if (r.price() != null) { c.setPrice(r.price()); c.setPriceLocked(true); }
        if (r.priceLocked() != null) c.setPriceLocked(r.priceLocked());
        return toView(c);
    }

    @Transactional
    public void delete(Long id) { repo.deleteById(id); }

    static InventoryDto.View toView(CardInventory c) {
        return new InventoryDto.View(c.getId(), c.getTcgPlayerId(), c.getName(), c.getSetName(), c.getCardNumber(), c.getImageUrl(),
                c.getVariant(), c.getCondition(), c.getPrice(), c.getQuantity(), c.isPriceLocked(), c.getPriceUpdatedAt());
    }
}
