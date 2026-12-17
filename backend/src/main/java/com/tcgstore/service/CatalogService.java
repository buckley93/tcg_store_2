package com.tcgstore.service;

import com.tcgstore.exception.ApiException;
import com.tcgstore.model.CardInventory;
import com.tcgstore.model.GradedCard;
import com.tcgstore.model.ItemType;
import com.tcgstore.model.MerchItem;
import com.tcgstore.repository.CardInventoryRepository;
import com.tcgstore.repository.GradedCardRepository;
import com.tcgstore.repository.MerchItemRepository;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** One place that knows how each kind of product is described, priced and stocked. */
@Service
public class CatalogService {
    public record Resolved(String description, String imageUrl, BigDecimal price, int stock) {}

    private final CardInventoryRepository cards;
    private final GradedCardRepository graded;
    private final MerchItemRepository merch;

    public CatalogService(CardInventoryRepository cards, GradedCardRepository graded, MerchItemRepository merch) {
        this.cards = cards; this.graded = graded; this.merch = merch;
    }

    @Transactional(readOnly = true)
    public Resolved resolve(ItemType type, Long id) {
        return switch (type) {
            case CARD -> describe(cards.findById(id).orElseThrow(() -> notFound()));
            case GRADED -> describe(graded.findById(id).orElseThrow(() -> notFound()));
            case MERCH -> describe(merch.findById(id).orElseThrow(() -> notFound()));
        };
    }

    /** Locks the row, checks stock and decrements it. Called inside the checkout transaction. */
    @Transactional
    public Resolved take(ItemType type, Long id, int qty) {
        switch (type) {
            case CARD -> {
                CardInventory c = cards.lockById(id).orElseThrow(() -> notFound());
                if (c.getQuantity() < qty) throw outOfStock(c.getName());
                c.setQuantity(c.getQuantity() - qty);
                return describe(c, c.getQuantity() + qty);
            }
            case GRADED -> {
                GradedCard g = graded.lockById(id).orElseThrow(() -> notFound());
                if (g.isSold()) throw outOfStock(g.getName());
                g.setSold(true);
                return describe(g);
            }
            default -> {
                MerchItem m = merch.lockById(id).orElseThrow(() -> notFound());
                if (m.getQuantity() < qty) throw outOfStock(m.getName());
                m.setQuantity(m.getQuantity() - qty);
                return describe(m, m.getQuantity() + qty);
            }
        }
    }

    @Transactional
    public void restock(ItemType type, Long id, int qty) {
        switch (type) {
            case CARD -> cards.lockById(id).ifPresent(c -> c.setQuantity(c.getQuantity() + qty));
            case GRADED -> graded.lockById(id).ifPresent(g -> g.setSold(false));
            case MERCH -> merch.lockById(id).ifPresent(m -> m.setQuantity(m.getQuantity() + qty));
        }
    }

    private Resolved describe(CardInventory c) { return describe(c, c.getQuantity()); }
    private Resolved describe(CardInventory c, int stock) {
        String set = c.getSetName() == null ? "" : " (" + c.getSetName() + (c.getCardNumber() == null ? "" : " #" + c.getCardNumber()) + ")";
        return new Resolved(c.getName() + set + " - " + c.getCondition(), c.getImageUrl(), c.getPrice(), stock);
    }

    private Resolved describe(GradedCard g) {
        String grade = g.getGrade().stripTrailingZeros().toPlainString();
        String label = g.isBlackLabel() ? " Black Label" : "";
        return new Resolved(g.getCompany() + " " + grade + label + " " + g.getName() + " (cert " + g.getCertNumber() + ")",
                g.getImageUrl(), g.getPrice(), g.isSold() ? 0 : 1);
    }

    private Resolved describe(MerchItem m) { return describe(m, m.getQuantity()); }
    private Resolved describe(MerchItem m, int stock) { return new Resolved(m.getName(), m.getImageUrl(), m.getPrice(), stock); }

    private ApiException notFound() { return new ApiException(HttpStatus.NOT_FOUND, "That item no longer exists"); }
    private ApiException outOfStock(String name) { return new ApiException(HttpStatus.CONFLICT, name + " is out of stock or has fewer copies than you requested"); }
}
