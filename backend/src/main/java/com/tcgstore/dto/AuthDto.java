package com.tcgstore.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDto {
    private AuthDto() {}
    public record Register(@Email @NotBlank String email, @Size(min = 8, max = 100) String password,
                           String firstName, String lastName,
                           @AssertTrue(message = "the Terms and Privacy Policy must be accepted") boolean acceptedTerms) {}
    public record Login(@NotBlank String email, @NotBlank String password) {}
    public record TokenResponse(String accessToken, String tokenType, long expiresInSeconds, UserDto.Profile user) {}
    public record VerifyEmail(@NotBlank String token) {}
    public record ForgotPassword(@Email @NotBlank String email) {}
    public record ResetPassword(@NotBlank String token, @Size(min = 8, max = 100) String newPassword) {}
}
