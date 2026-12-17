package com.tcgstore;

import com.tcgstore.config.AppProperties;
import java.math.BigDecimal;
import java.util.Base64;

/** Builds an AppProperties for unit tests without starting Spring. */
public final class TestProps {
    private TestProps() {}

    public static AppProperties props() { return build(Base64.getEncoder().encodeToString(new byte[32]), 1000); }
    public static AppProperties withEncryptionKey(String key) { return build(key, 1000); }
    public static AppProperties withAuthLimit(int perMinute) { return build(Base64.getEncoder().encodeToString(new byte[32]), perMinute); }

    private static AppProperties build(String key, int authLimit) {
        return new AppProperties("test-secret-test-secret-test-secret-123456", 60, key, "http://localhost",
                "owner@test.com", "noreply@test.com", "http://localhost:5173", "", "",
                30, new AppProperties.Security(3, 15, authLimit), 7,
                new AppProperties.Stripe("sk_test_x", "whsec_test"),
                new AppProperties.PriceTracker("", "https://example.invalid"),
                new AppProperties.PriceCharting("pc_test_token", "https://example.invalid", new BigDecimal("1.10")),
                new AppProperties.Pricing("0 0 4 * * *"),
                new AppProperties.Catalog("english", true, 1000, "0 30 4 * * *"), new AppProperties.Tax(false),
                new AppProperties.Shipping("", BigDecimal.ZERO, new AppProperties.Parcel(9, 6, 2, 2.0, 0.5, 4.0, 8.0),
                        new AppProperties.From("Store", "1 Main St", "", "Highland", "IN", "46322", "2195550100")),
                new AppProperties.Resilience(1000, 1000, 3, 1, 5, 60, 0, 0));
    }
}
