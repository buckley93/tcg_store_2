package com.tcgstore.resilience;

import com.tcgstore.config.AppProperties;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Wraps every outgoing call to a provider with: a minimum gap between calls (so we stay under their rate limit),
 * retries with exponential backoff for temporary failures (network errors and HTTP 5xx), and a circuit breaker.
 *
 * Not retried: 4xx answers (our mistake, retrying can't help) and 429 (we are already over the limit, so we back off
 * instead of adding more traffic). Calls that must never repeat (buying a shipping label) use {@link #callOnce}.
 */
public class ResilientCaller {
    private static final Logger log = LoggerFactory.getLogger(ResilientCaller.class);

    public interface Sleeper { void sleep(long millis); }

    private final String provider;
    private final int maxAttempts;
    private final long baseDelayMillis;
    private final long minIntervalMillis;
    private final CircuitBreaker breaker;
    private final Sleeper sleeper;
    private final LongSupplier clock;
    private long lastCallAt;

    public ResilientCaller(String provider, int maxAttempts, long baseDelayMillis, int failureThreshold, long openMillis, long minIntervalMillis) {
        this(provider, maxAttempts, baseDelayMillis, failureThreshold, openMillis, minIntervalMillis, System::currentTimeMillis, ResilientCaller::realSleep);
    }

    ResilientCaller(String provider, int maxAttempts, long baseDelayMillis, int failureThreshold, long openMillis, long minIntervalMillis,
                    LongSupplier clock, Sleeper sleeper) {
        this.provider = provider; this.maxAttempts = Math.max(1, maxAttempts); this.baseDelayMillis = baseDelayMillis;
        this.minIntervalMillis = minIntervalMillis; this.clock = clock; this.sleeper = sleeper;
        this.breaker = new CircuitBreaker(provider, failureThreshold, openMillis, clock);
    }

    /** Standard setup from the app's resilience settings. */
    public static ResilientCaller from(String provider, AppProperties.Resilience r, int maxAttempts, int minIntervalMillis) {
        return new ResilientCaller(provider, maxAttempts, r.retryDelayMs(), r.failureThreshold(), r.openSeconds() * 1000L, minIntervalMillis);
    }

    /** Request factory with connect/read timeouts, so a hung provider can't hang us. */
    public static SimpleClientHttpRequestFactory requestFactory(AppProperties.Resilience r) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(r.connectTimeoutMs());
        f.setReadTimeout(r.readTimeoutMs());
        return f;
    }

    public <T> T call(Supplier<T> action) { return execute(action, maxAttempts); }

    /** For calls that must not be repeated automatically (still throttled and circuit-protected). */
    public <T> T callOnce(Supplier<T> action) { return execute(action, 1); }

    public CircuitBreaker.State state() { return breaker.state(); }

    private <T> T execute(Supplier<T> action, int attempts) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            breaker.beforeCall();     // throws instantly while the circuit is open
            throttle();
            try {
                T result = action.get();
                breaker.onSuccess();
                return result;
            } catch (RuntimeException e) {
                if (isRateLimited(e)) { breaker.onFailure(); throw e; }          // back off, don't retry
                if (!isTemporary(e)) { breaker.onSuccess(); throw e; }          // the provider answered; the request was the problem
                breaker.onFailure();
                last = e;
                if (attempt < attempts) {
                    long delay = baseDelayMillis * (1L << (attempt - 1));
                    delay += (long) (Math.random() * baseDelayMillis / 2);       // jitter, so retries don't all land together
                    log.warn("{}: temporary failure ({}), retrying in {} ms (attempt {} of {})", provider, e.getClass().getSimpleName(), delay, attempt, attempts);
                    sleeper.sleep(delay);
                }
            }
        }
        throw last;
    }

    static boolean isRateLimited(RuntimeException e) {
        return e instanceof RestClientResponseException r && r.getStatusCode().value() == 429;
    }

    static boolean isTemporary(RuntimeException e) {
        if (e instanceof ResourceAccessException) return true;                    // connection refused, reset, timeout
        return e instanceof RestClientResponseException r && r.getStatusCode().is5xxServerError();
    }

    private synchronized void throttle() {
        if (minIntervalMillis <= 0) return;
        long wait = minIntervalMillis - (clock.getAsLong() - lastCallAt);
        if (wait > 0) sleeper.sleep(wait);
        lastCallAt = clock.getAsLong();
    }

    private static void realSleep(long millis) {
        try { Thread.sleep(millis); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
