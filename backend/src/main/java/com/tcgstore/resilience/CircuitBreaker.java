package com.tcgstore.resilience;

import com.tcgstore.exception.ProviderUnavailableException;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stops calling a provider that keeps failing, so we don't pile requests onto a struggling service (or burn time on
 * timeouts). CLOSED = normal. After N failures in a row it OPENS and every call fails instantly. After the open period it
 * lets exactly one trial call through (HALF_OPEN): success closes it again, failure re-opens it.
 */
public class CircuitBreaker {
    private static final Logger log = LoggerFactory.getLogger(CircuitBreaker.class);
    public enum State { CLOSED, OPEN, HALF_OPEN }

    private final String name;
    private final int failureThreshold;
    private final long openMillis;
    private final LongSupplier clock;
    private State state = State.CLOSED;
    private int failures;
    private long openedAt;
    private boolean probing;

    public CircuitBreaker(String name, int failureThreshold, long openMillis, LongSupplier clock) {
        this.name = name; this.failureThreshold = failureThreshold; this.openMillis = openMillis; this.clock = clock;
    }

    /** Call before every request. Throws ProviderUnavailableException if the call must not be made. */
    public synchronized void beforeCall() {
        if (state == State.OPEN) {
            if (clock.getAsLong() - openedAt < openMillis) throw new ProviderUnavailableException(name);
            state = State.HALF_OPEN;
            probing = false;
            log.info("{}: circuit half-open, allowing one trial call", name);
        }
        if (state == State.HALF_OPEN) {
            if (probing) throw new ProviderUnavailableException(name);   // someone else is already testing it
            probing = true;
        }
    }

    public synchronized void onSuccess() {
        if (state != State.CLOSED) log.info("{}: circuit closed again", name);
        state = State.CLOSED; failures = 0; probing = false;
    }

    public synchronized void onFailure() {
        if (state == State.HALF_OPEN) { trip(); return; }
        if (++failures >= failureThreshold) trip();
    }

    private void trip() {
        state = State.OPEN; openedAt = clock.getAsLong(); failures = 0; probing = false;
        log.warn("{}: circuit OPEN after repeated failures; calls are paused for {} seconds", name, openMillis / 1000);
    }

    public synchronized State state() { return state; }
}
