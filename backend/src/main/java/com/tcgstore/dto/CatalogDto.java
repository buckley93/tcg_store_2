package com.tcgstore.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public final class CatalogDto {
    private CatalogDto() {}

    /** A PriceCharting search hit (used internally to find the PriceCharting product for a card). */
    public record Hit(String pcId, String name, String number, String set) {}

    /** One printing of a card, as returned by the price provider's catalog search. */
    public record Printing(String tcgPlayerId, String name, String setName, String cardNumber, String rarity,
                           String imageUrl, BigDecimal marketPrice) {}
    public record Page(List<Printing> items, int total, boolean hasMore) {}

    /** How many of a condition you currently hold (id is the inventory row, null if you have none). */
    public record StockCell(Long id, int quantity) {}
    public record PrintingView(String tcgPlayerId, String name, String setName, String cardNumber, String rarity,
                               String imageUrl, BigDecimal marketPrice, Map<String, StockCell> stock) {}
    public record PageView(List<PrintingView> items, int total, boolean hasMore) {}

    public record Link(String priceChartingId) {}
}
