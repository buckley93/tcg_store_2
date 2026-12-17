package com.tcgstore.exception;

import org.springframework.http.HttpStatus;

/** Thrown immediately (without calling out) while a provider's circuit breaker is open. */
public class ProviderUnavailableException extends ApiException {
    public ProviderUnavailableException(String provider) {
        super(HttpStatus.SERVICE_UNAVAILABLE, provider + " is temporarily unavailable. Please try again in a minute.");
    }
}
