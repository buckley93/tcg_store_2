package com.tcgstore.resilience;

import static org.junit.jupiter.api.Assertions.*;

import com.tcgstore.exception.ProviderUnavailableException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

class ResilientCallerTest {
    private AtomicLong now;
    private List<Long> sleeps;
    private AtomicInteger calls;

    @BeforeEach void setUp() {
        now = new AtomicLong(1_000_000);          // a clock we control, so tests never really wait
        sleeps = new ArrayList<>();
        calls = new AtomicInteger();
    }

    private ResilientCaller caller(int attempts, int threshold, long minInterval) {
        return new ResilientCaller("The provider", attempts, 100, threshold, 60_000, minInterval, now::get, ms -> { sleeps.add(ms); now.addAndGet(ms); });
    }

    private static RuntimeException serverError() { return HttpServerErrorException.create(HttpStatus.BAD_GATEWAY, "bad gateway", HttpHeaders.EMPTY, new byte[0], null); }
    private static RuntimeException clientError(HttpStatus s) { return HttpClientErrorException.create(s, s.name(), HttpHeaders.EMPTY, new byte[0], null); }
    private static RuntimeException networkError() { return new ResourceAccessException("timed out"); }

    private String failing(ResilientCaller c, RuntimeException error) {
        return c.call(() -> { calls.incrementAndGet(); throw error; });
    }

    // ---------- retries
    @Test void temporaryFailuresAreRetriedWithGrowingDelaysUntilItWorks() {
        String result = caller(3, 5, 0).call(() -> {
            if (calls.incrementAndGet() < 3) throw networkError();
            return "ok";
        });
        assertEquals("ok", result);
        assertEquals(3, calls.get());
        assertEquals(2, sleeps.size());
        assertTrue(sleeps.get(0) >= 100 && sleeps.get(0) < 150, "first delay is the base plus a little jitter");
        assertTrue(sleeps.get(1) >= 200 && sleeps.get(1) < 250, "second delay doubles");
    }

    @Test void givesUpAfterTheMaximumAttemptsAndThrowsTheLastError() {
        assertThrows(HttpServerErrorException.class, () -> failing(caller(3, 10, 0), serverError()));
        assertEquals(3, calls.get());
    }

    @Test void clientErrorsAreNotRetried() {
        assertThrows(HttpClientErrorException.class, () -> failing(caller(3, 5, 0), clientError(HttpStatus.NOT_FOUND)));
        assertEquals(1, calls.get());
        assertTrue(sleeps.isEmpty());
    }

    @Test void rateLimitingIsNotRetriedBecauseThatWouldAddMoreTraffic() {
        assertThrows(HttpClientErrorException.class, () -> failing(caller(3, 5, 0), clientError(HttpStatus.TOO_MANY_REQUESTS)));
        assertEquals(1, calls.get());
    }

    @Test void callOnceNeverRepeatsEvenForTemporaryFailures() {
        assertThrows(HttpServerErrorException.class, () -> caller(3, 5, 0).callOnce(() -> { calls.incrementAndGet(); throw serverError(); }));
        assertEquals(1, calls.get());
    }

    // ---------- circuit breaker
    @Test void opensAfterRepeatedFailuresAndThenFailsInstantlyWithoutCallingOut() {
        ResilientCaller c = caller(1, 3, 0);
        for (int i = 0; i < 3; i++) assertThrows(HttpServerErrorException.class, () -> failing(c, serverError()));
        assertEquals(CircuitBreaker.State.OPEN, c.state());
        int before = calls.get();
        assertThrows(ProviderUnavailableException.class, () -> failing(c, serverError()));
        assertEquals(before, calls.get(), "no request was sent while the circuit was open");
    }

    @Test void aSuccessResetsTheFailureCount() {
        ResilientCaller c = caller(1, 3, 0);
        assertThrows(HttpServerErrorException.class, () -> failing(c, serverError()));
        assertThrows(HttpServerErrorException.class, () -> failing(c, serverError()));
        assertEquals("ok", c.call(() -> "ok"));
        assertThrows(HttpServerErrorException.class, () -> failing(c, serverError()));
        assertThrows(HttpServerErrorException.class, () -> failing(c, serverError()));
        assertEquals(CircuitBreaker.State.CLOSED, c.state());
    }

    @Test void ourOwnMistakesNeverOpenTheCircuit() {
        ResilientCaller c = caller(1, 2, 0);
        for (int i = 0; i < 6; i++) assertThrows(HttpClientErrorException.class, () -> failing(c, clientError(HttpStatus.NOT_FOUND)));
        assertEquals(CircuitBreaker.State.CLOSED, c.state());
    }

    @Test void repeatedRateLimitingOpensTheCircuitSoWeStopHammering() {
        ResilientCaller c = caller(1, 2, 0);
        for (int i = 0; i < 2; i++) assertThrows(HttpClientErrorException.class, () -> failing(c, clientError(HttpStatus.TOO_MANY_REQUESTS)));
        assertThrows(ProviderUnavailableException.class, () -> failing(c, clientError(HttpStatus.TOO_MANY_REQUESTS)));
        assertEquals(2, calls.get());
    }

    @Test void afterTheOpenPeriodATrialCallIsAllowedAndSuccessClosesTheCircuit() {
        ResilientCaller c = caller(1, 2, 0);
        for (int i = 0; i < 2; i++) assertThrows(HttpServerErrorException.class, () -> failing(c, serverError()));
        assertThrows(ProviderUnavailableException.class, () -> c.call(() -> "x"));
        now.addAndGet(60_001);
        assertEquals("back", c.call(() -> "back"));
        assertEquals(CircuitBreaker.State.CLOSED, c.state());
    }

    @Test void aFailedTrialCallOpensTheCircuitAgain() {
        ResilientCaller c = caller(1, 2, 0);
        for (int i = 0; i < 2; i++) assertThrows(HttpServerErrorException.class, () -> failing(c, serverError()));
        now.addAndGet(60_001);
        assertThrows(HttpServerErrorException.class, () -> failing(c, serverError()));      // the trial fails
        assertEquals(CircuitBreaker.State.OPEN, c.state());
        assertThrows(ProviderUnavailableException.class, () -> c.call(() -> "x"));
    }

    @Test void onlyOneTrialCallIsAllowedWhileTesting() {
        CircuitBreaker b = new CircuitBreaker("P", 1, 1000, now::get);
        b.beforeCall(); b.onFailure();                         // opens
        now.addAndGet(1001);
        assertDoesNotThrow(b::beforeCall);                    // the single trial
        assertThrows(ProviderUnavailableException.class, b::beforeCall);   // others wait for its result
        b.onSuccess();
        assertDoesNotThrow(b::beforeCall);
    }

    // ---------- rate limit
    @Test void callsAreSpacedToStayUnderTheProvidersRateLimit() {
        ResilientCaller c = caller(1, 5, 1000);
        c.call(() -> "first");
        c.call(() -> "second");
        assertEquals(List.of(1000L), sleeps, "the second call waited out the minimum gap; the first did not wait");
    }
}
