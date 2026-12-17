package com.tcgstore.controller;

import com.tcgstore.dto.CatalogDto;
import com.tcgstore.service.CardCatalogService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin card lookup: type a name, get every printing ever made. Used for both singles and slabs. */
@RestController
public class CatalogSearchController {
    private final CardCatalogService catalog;
    public CatalogSearchController(CardCatalogService catalog) { this.catalog = catalog; }

    @GetMapping("/api/admin/catalog/search")
    public CatalogDto.PageView search(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String set,
                                      @RequestParam(defaultValue = "0") int offset) {
        return catalog.search(q, set, offset);
    }

    @GetMapping("/api/admin/catalog/sets")
    public List<String> sets() { return catalog.sets(); }

    /** Finds the matching PriceCharting product for a chosen printing (null when it can't be matched safely). */
    @GetMapping("/api/admin/catalog/pricecharting-link")
    public CatalogDto.Link link(@RequestParam String tcgPlayerId, @RequestParam String name,
                                @RequestParam(defaultValue = "") String set, @RequestParam(defaultValue = "") String number) {
        return catalog.priceChartingLink(tcgPlayerId, name, set, number);
    }
}
