package com.tcgstore.dto;

import com.tcgstore.model.GradingCompany;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

public final class GradedCardDto {
    private GradedCardDto() {}
    public record View(Long id, String name, String setName, String cardNumber, String imageUrl, GradingCompany company,
                       String certNumber, BigDecimal grade, boolean blackLabel, BigDecimal price, boolean sold,
                       String priceChartingId, boolean autoPrice, Instant priceUpdatedAt) {}

    /** price may be omitted when autoPrice is true: it is then looked up from PriceCharting. */
    public record Request(@NotBlank String name, String setName, String cardNumber, String imageUrl,
                          @NotNull GradingCompany company, @NotBlank String certNumber,
                          @NotNull @DecimalMin("1") @DecimalMax("10") BigDecimal grade,
                          boolean blackLabel, BigDecimal price, String priceChartingId, boolean autoPrice) {}

    /** What PriceCharting says this slab is worth, and the price after your markup. */
    public record Suggestion(BigDecimal marketValue, BigDecimal suggestedPrice) {}
}
