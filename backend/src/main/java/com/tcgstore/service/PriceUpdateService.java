package com.tcgstore.service;

import com.tcgstore.exception.ApiException;
import com.tcgstore.exception.ProviderUnavailableException;
import com.tcgstore.model.CardInventory;
import com.tcgstore.model.GradedCard;
import com.tcgstore.repository.CardInventoryRepository;
import com.tcgstore.repository.GradedCardRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * The "check every card's price" script. Run daily by DailyPriceUpdateJob or on demand by an admin.
 * Calls to the providers are spaced, retried and circuit-protected inside the provider services; when a provider is
 * down or out of credits these loops stop early instead of hammering it.
 */
@Service
public class PriceUpdateService {
    private static final Logger log = LoggerFactory.getLogger(PriceUpdateService.class);

    public record Result(int updated, int missing, int cards) {}

    private final CardInventoryRepository cards;
    private final PriceTrackerService prices;
    private final GradedCardRepository graded;
    private final PriceChartingService priceCharting;

    public PriceUpdateService(CardInventoryRepository cards, PriceTrackerService prices,
                              GradedCardRepository graded, PriceChartingService priceCharting) {
        this.cards = cards; this.prices = prices; this.graded = graded; this.priceCharting = priceCharting;
    }

    /** Refreshes every single whose price isn't locked. Stops early if the provider is unavailable or its limit is reached. */
    public Result refreshAll() {
        int updated = 0, missing = 0;
        List<String> ids = cards.findUnlockedPlayerIds();   // admin-locked prices are skipped
        log.info("Price refresh started for {} cards", ids.size());
        for (String id : ids) {
            for (CardInventory row : cards.findByTcgPlayerIdAndPriceLockedFalse(id)) {
                Optional<BigDecimal> p;
                try {
                    p = prices.priceFor(id, row.getVariant(), row.getCondition());   // calls are spaced by the provider guard
                } catch (ApiException e) {
                    log.error("Price refresh stopped early after {} updates: {}", updated, e.getMessage());
                    return new Result(updated, missing, ids.size());
                }
                if (p.isPresent()) {
                    row.setPrice(p.get());
                    row.setPriceUpdatedAt(Instant.now());
                    cards.save(row);
                    updated++;
                } else {
                    missing++;   // no data for this exact condition: keep the previous price, admin can set one by hand
                    log.warn("No {} price found for card {} ({}); price left unchanged", row.getCondition(), id, row.getName());
                }
            }
        }
        log.info("Price refresh finished: {} updated, {} without data", updated, missing);
        return new Result(updated, missing, ids.size());
    }

    /** Keeps slabs that opted in to automatic pricing in step with PriceCharting. Slabs priced by hand are never touched. */
    public Result refreshGraded() {
        if (!priceCharting.enabled()) return new Result(0, 0, 0);
        List<GradedCard> slabs = graded.findByAutoPriceTrueAndSoldFalse();
        int updated = 0, missing = 0;
        for (GradedCard g : slabs) {
            try {
                var s = priceCharting.suggestedPrice(g.getPriceChartingId(), g.getCompany(), g.getGrade(), g.isBlackLabel());
                if (s.isPresent()) {
                    g.setPrice(s.get().suggestedPrice());
                    g.setPriceUpdatedAt(Instant.now());
                    graded.save(g);
                    updated++;
                } else {
                    missing++;
                    log.warn("PriceCharting has no value for slab {} ({} {}); price left unchanged", g.getId(), g.getCompany(), g.getGrade());
                }
            } catch (ApiException e) {
                if (e instanceof ProviderUnavailableException || e.getStatus() == HttpStatus.TOO_MANY_REQUESTS) {
                    log.error("Slab price refresh stopped early: {}", e.getMessage());
                    break;
                }
                missing++;
                log.warn("PriceCharting lookup failed for slab {}: {}", g.getId(), e.getMessage());
            }
        }
        log.info("Slab price refresh finished: {} updated, {} without data", updated, missing);
        return new Result(updated, missing, slabs.size());
    }
}
