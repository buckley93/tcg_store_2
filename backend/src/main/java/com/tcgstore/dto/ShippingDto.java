package com.tcgstore.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public final class ShippingDto {
    private ShippingDto() {}
    public record RateRequest(@Valid @NotNull AddressDto.Request address) {}
    /** One purchasable shipping choice. shipmentId + rateId are echoed back at checkout and re-verified server side. */
    public record RateOption(String shipmentId, String rateId, String carrier, String service,
                             BigDecimal amount, Integer estimatedDays) {}
}
