package com.tcgstore.dto;

import com.tcgstore.model.CardCondition;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

public final class InventoryDto {
    private InventoryDto() {}
    public record View(Long id, String tcgPlayerId, String name, String setName, String cardNumber, String imageUrl,
                       String variant, CardCondition condition, BigDecimal price, int quantity,
                       boolean priceLocked, Instant priceUpdatedAt) {}

    /** Admin adds a card by TCGplayer product id; name/image/price for that condition are looked up automatically. */
    public record Create(@NotBlank String tcgPlayerId, @NotNull CardCondition condition, @Min(0) int quantity,
                         String variant, BigDecimal price) {}

    /** A card set and how many different in-stock cards it has, for the shop's "browse by set" filter. */
    public record SetCount(String name, long count) {}

    /** +1 / -1 (or any amount) of one condition of one printing. Creates the inventory row when adding to a card you don't stock yet. */
    public record Adjust(@NotBlank String tcgPlayerId, @NotNull CardCondition condition, int delta,
                         String name, String setName, String cardNumber, String imageUrl, BigDecimal price) {}
    public record Delta(int delta) {}

    /** Any field left null is unchanged. Setting a price locks it from the daily update unless priceLocked=false. */
    public record Update(BigDecimal price, @Min(0) Integer quantity, Boolean priceLocked) {}
}
