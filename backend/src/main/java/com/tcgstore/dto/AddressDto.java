package com.tcgstore.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public final class AddressDto {
    private AddressDto() {}
    /** US addresses only for now (no customs handling). State is the 2-letter code, country must be US. */
    public record Request(@NotBlank String fullName, @NotBlank String line1, String line2, @NotBlank String city,
                          @Pattern(regexp = "^[A-Za-z]{2}$", message = "must be a 2-letter state code") String state,
                          @NotBlank String postalCode,
                          @Pattern(regexp = "^(?i)US$", message = "we currently ship within the US only") String country) {}
    public record Response(String fullName, String line1, String line2, String city, String state,
                           String postalCode, String country) {}
}
