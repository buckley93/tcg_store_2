package com.tcgstore.controller;

import com.tcgstore.dto.InventoryDto;
import com.tcgstore.service.InventoryService;
import com.tcgstore.service.PriceUpdateService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
public class InventoryController {
    private final InventoryService inventory;
    private final PriceUpdateService priceUpdates;
    public InventoryController(InventoryService inventory, PriceUpdateService priceUpdates) { this.inventory = inventory; this.priceUpdates = priceUpdates; }

    // ---- public storefront
    @GetMapping("/api/cards")
    public List<InventoryDto.View> list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String set) { return inventory.list(q, set, true); }

    @GetMapping("/api/cards/sets")
    public List<InventoryDto.SetCount> sets() { return inventory.sets(); }

    // ---- admin
    @GetMapping("/api/admin/cards")
    public List<InventoryDto.View> listAll(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String set) { return inventory.list(q, set, false); }

    /** Add (+n) or remove (-n) copies of one condition of a printing, creating the stock row the first time. */
    @PostMapping("/api/admin/cards/adjust")
    public InventoryDto.View adjust(@Valid @RequestBody InventoryDto.Adjust r) { return inventory.adjust(r); }

    @PostMapping("/api/admin/cards/{id}/adjust")
    public InventoryDto.View adjustRow(@PathVariable Long id, @RequestBody InventoryDto.Delta r) { return inventory.adjustById(id, r.delta()); }

    @PostMapping("/api/admin/cards")
    public InventoryDto.View create(@Valid @RequestBody InventoryDto.Create r) { return inventory.create(r); }

    @PatchMapping("/api/admin/cards/{id}")
    public InventoryDto.View update(@PathVariable Long id, @Valid @RequestBody InventoryDto.Update r) { return inventory.update(id, r); }

    @DeleteMapping("/api/admin/cards/{id}")
    public void delete(@PathVariable Long id) { inventory.delete(id); }

    @PostMapping("/api/admin/cards/refresh-prices")
    public Map<String, Integer> refresh() {
        var r = priceUpdates.refreshAll();
        var g = priceUpdates.refreshGraded();
        return Map.of("updated", r.updated(), "withoutData", r.missing(), "slabsUpdated", g.updated(), "slabsWithoutData", g.missing());
    }
}
