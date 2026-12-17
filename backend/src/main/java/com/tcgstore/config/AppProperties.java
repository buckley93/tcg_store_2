package com.tcgstore.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed view of the "app" section in application.yml (values come from environment variables). */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String jwtSecret, int jwtTtlMinutes, String encryptionKey, String corsOrigins,
        String ownerEmail, String mailFrom, String frontendUrl, String adminEmail, String adminPassword,
        int unpaidOrderMinutes, Security security, int orderRetentionYears,
        Stripe stripe, PriceTracker priceTracker, PriceCharting priceCharting, Pricing pricing, Catalog catalog, Tax tax, Shipping shipping, Resilience resilience) {

    public record Security(int maxFailedLogins, int lockoutMinutes, int authRequestsPerMinute) {}
    public record Stripe(String secretKey, String webhookSecret) {}
    public record PriceTracker(String apiKey, String baseUrl) {}
    public record PriceCharting(String apiKey, String baseUrl, BigDecimal gradedMarkup) {}
    /** Outgoing-call protection: timeouts, retries, circuit breaker, and the gap kept between calls to rate-limited providers. */
    public record Resilience(int connectTimeoutMs, int readTimeoutMs, int maxAttempts, int retryDelayMs, int failureThreshold,
                             int openSeconds, int trackerMinIntervalMs, int chartingMinIntervalMs) {}
    public record Catalog(String language, boolean autoDownloadNewSets, int dailyCreditBudget, String cron) {}
    public record Pricing(String cron) {}
    public record Tax(boolean enabled) {}
    public record Shipping(String easypostApiKey, BigDecimal handlingFee, Parcel parcel, From from) {}
    public record Parcel(double lengthIn, double widthIn, double heightIn, double baseWeightOz,
                         double cardOz, double gradedOz, double merchOz) {}
    public record From(String name, String street1, String street2, String city, String state, String zip, String phone) {}
}
