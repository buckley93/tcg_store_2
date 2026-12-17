package com.tcgstore.dto;

public final class PaymentDto {
    private PaymentDto() {}
    public record SetupIntentResponse(String clientSecret) {}
    public record MethodResponse(Long id, String brand, String last4, Integer expMonth, Integer expYear) {}
}
