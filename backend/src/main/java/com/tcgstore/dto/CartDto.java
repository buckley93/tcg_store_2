package com.tcgstore.dto;

import com.tcgstore.model.ItemType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public final class CartDto {
    private CartDto() {}
    public record AddRequest(@NotNull ItemType itemType, @NotNull Long itemId, @Min(1) int quantity) {}
    public record QuantityRequest(@Min(0) int quantity) {}
    public record Line(Long id, ItemType itemType, Long itemId, String description, String imageUrl,
                       BigDecimal unitPrice, int quantity, BigDecimal lineTotal, int available) {}
    public record View(List<Line> lines, BigDecimal subtotal, BigDecimal shipping, BigDecimal total) {}
}
