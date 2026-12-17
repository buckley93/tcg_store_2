package com.tcgstore.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public final class MerchDto {
    private MerchDto() {}
    public record View(Long id, String name, String description, String imageUrl, String category,
                       BigDecimal price, int quantity) {}
    public record Request(@NotBlank String name, String description, String imageUrl, String category,
                          @NotNull @DecimalMin("0.01") BigDecimal price, @Min(0) int quantity) {}
}
