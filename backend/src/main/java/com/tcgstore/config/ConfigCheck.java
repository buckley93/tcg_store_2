package com.tcgstore.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Refuses to start with an unsafe JWT secret, and shouts (to logs and Sentry) about missing integration keys. */
@Component
public class ConfigCheck implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ConfigCheck.class);
    private final AppProperties p;
    public ConfigCheck(AppProperties p) { this.p = p; }

    @Override
    public void run(ApplicationArguments args) {
        if (p.jwtSecret() == null || p.jwtSecret().contains("change-me"))
            throw new IllegalStateException("JWT_SECRET is not set (or still the placeholder). Generate one with: openssl rand -base64 48");
        missing("STRIPE_SECRET_KEY", p.stripe().secretKey());
        missing("STRIPE_WEBHOOK_SECRET", p.stripe().webhookSecret());
        missing("EASYPOST_API_KEY", p.shipping().easypostApiKey());
        missing("PRICE_TRACKER_API_KEY", p.priceTracker().apiKey());
        if (p.priceCharting().apiKey() == null || p.priceCharting().apiKey().isBlank()) log.warn("PRICECHARTING_API_KEY not set: Admin card search and slab auto-pricing are off (you can still enter everything by hand)");
        missing("SHIP_FROM_STREET1 / SHIP_FROM_ZIP", p.shipping().from().street1() == null || p.shipping().from().street1().isBlank() ? null : p.shipping().from().zip());
        missing("OWNER_EMAIL", "owner@example.com".equals(p.ownerEmail()) ? null : p.ownerEmail());
    }

    private void missing(String name, String value) {
        if (value == null || value.isBlank()) log.error("Configuration missing: {} (the related feature will not work)", name);
    }
}
