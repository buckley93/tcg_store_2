package com.tcgstore.service;

import com.tcgstore.dto.CatalogDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.CatalogCard;
import com.tcgstore.model.CatalogSet;
import com.tcgstore.model.CatalogSetStatus;
import com.tcgstore.repository.CatalogCardRepository;
import com.tcgstore.repository.CatalogSetRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Admin "add by name". Searches the local copy of the catalog (instant, free); only when the local copy is empty, or
 * a set hasn't been downloaded yet and nothing local matched, does it ask the provider live (and remembers the answer).
 */
@Service
public class CardCatalogService {
    private static final Logger log = LoggerFactory.getLogger(CardCatalogService.class);
    static final int PAGE_SIZE = 20;

    private final PriceTrackerService prices;
    private final InventoryService inventory;
    private final PriceChartingService priceCharting;
    private final CatalogCardRepository cards;
    private final CatalogSetRepository sets;
    private final CatalogStore store;

    public CardCatalogService(PriceTrackerService prices, InventoryService inventory, PriceChartingService priceCharting,
                              CatalogCardRepository cards, CatalogSetRepository sets, CatalogStore store) {
        this.prices = prices; this.inventory = inventory; this.priceCharting = priceCharting;
        this.cards = cards; this.sets = sets; this.store = store;
    }

    public CatalogDto.PageView search(String q, String set, int offset) {
        boolean hasQuery = q != null && q.trim().length() >= 2;
        boolean hasSet = set != null && !set.isBlank();
        if (!hasQuery && !hasSet) throw new ApiException(HttpStatus.BAD_REQUEST, "Type at least 2 letters of the card name, or choose a set");
        String query = hasQuery ? q.trim() : "";
        String setName = hasSet ? set.trim() : "";
        int off = Math.max(0, offset);

        CatalogDto.Page page;
        if (cards.count() > 0) {
            page = localSearch(query, setName, off);
            if (page.items().isEmpty() && off == 0 && hasUndownloadedSets()) page = liveAndRemember(query, setName, off);
        } else {
            page = liveAndRemember(query, setName, off);
        }

        Map<String, Map<String, CatalogDto.StockCell>> stock = inventory.stockFor(page.items().stream().map(CatalogDto.Printing::tcgPlayerId).toList());
        List<CatalogDto.PrintingView> views = page.items().stream().map(p -> new CatalogDto.PrintingView(
                p.tcgPlayerId(), p.name(), p.setName(), p.cardNumber(), p.rarity(), p.imageUrl(), p.marketPrice(),
                stock.getOrDefault(p.tcgPlayerId(), new HashMap<>()))).toList();
        return new CatalogDto.PageView(views, page.total(), page.hasMore());
    }

    /** Names of downloaded sets for the dropdown (falls back to the provider's list before anything is downloaded). */
    public List<String> sets() {
        List<String> local = sets.findByStatusOrderByNameAsc(CatalogSetStatus.COMPLETE).stream().map(CatalogSet::getName).toList();
        return local.isEmpty() ? prices.sets() : local;
    }

    /** The PriceCharting product for a printing, so a slab of it can be priced automatically. Empty if it can't be matched safely. */
    public CatalogDto.Link priceChartingLink(String tcgPlayerId, String name, String set, String number) {
        return new CatalogDto.Link(priceCharting.findProductId(name, set, number, tcgPlayerId).orElse(null));
    }

    // ------------------------------------------------------------------

    private CatalogDto.Page localSearch(String q, String setName, int offset) {
        Specification<CatalogCard> spec = (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            for (String token : tokens(q)) {
                String like = "%" + escape(token) + "%";
                all.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like, '\\'),
                        cb.like(cb.lower(root.get("setName")), like, '\\'),
                        cb.equal(cb.lower(root.get("cardNumber")), token)));
            }
            if (!setName.isEmpty()) all.add(cb.equal(root.get("setName"), setName));
            return cb.and(all.toArray(new Predicate[0]));
        };
        Sort order = Sort.by(Sort.Order.desc("setReleaseDate").nullsLast(), Sort.Order.asc("setName"), Sort.Order.asc("cardNumber"));
        Page<CatalogCard> result = cards.findAll(spec, PageRequest.of(offset / PAGE_SIZE, PAGE_SIZE, order));
        List<CatalogDto.Printing> items = result.getContent().stream().map(c -> new CatalogDto.Printing(
                c.getTcgPlayerId(), c.getName(), c.getSetName(), c.getCardNumber(), c.getRarity(), c.getImageUrl(), null)).toList();
        return new CatalogDto.Page(items, (int) result.getTotalElements(), result.hasNext());
    }

    private CatalogDto.Page liveAndRemember(String q, String setName, int offset) {
        CatalogDto.Page live = prices.search(q, setName, offset, PAGE_SIZE);
        try { store.remember(live.items()); }
        catch (Exception e) { log.warn("Could not save live search results to the local catalog: {}", e.getClass().getSimpleName()); }
        return live;
    }

    private boolean hasUndownloadedSets() {
        return sets.countByStatus(CatalogSetStatus.PENDING) + sets.countByStatus(CatalogSetStatus.FAILED) > 0;
    }

    static List<String> tokens(String q) {
        return Arrays.stream(q.toLowerCase().trim().split("\\s+")).filter(t -> !t.isBlank()).toList();
    }

    private static String escape(String t) { return t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"); }
}
