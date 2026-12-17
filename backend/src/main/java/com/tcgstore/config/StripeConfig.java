package com.tcgstore.config;

import com.stripe.Stripe;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StripeConfig {
    private final AppProperties props;
    public StripeConfig(AppProperties props) { this.props = props; }

    @PostConstruct
    void init() {
        Stripe.apiKey = props.stripe().secretKey();
        Stripe.setConnectTimeout(props.resilience().connectTimeoutMs());
        Stripe.setReadTimeout(30_000);          // payments can legitimately take a while
        Stripe.setMaxNetworkRetries(2);         // the SDK retries safely using idempotency keys
    }
}
