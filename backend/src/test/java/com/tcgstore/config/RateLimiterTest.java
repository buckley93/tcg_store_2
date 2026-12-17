package com.tcgstore.config;

import static org.junit.jupiter.api.Assertions.*;

import com.tcgstore.TestProps;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimiterTest {
    @Test void allowsUpToTheLimitThenBlocksUntilTheWindowPasses() {
        RateLimiter limiter = new RateLimiter();
        assertTrue(limiter.allow("ip", 2, 1000, 0));
        assertTrue(limiter.allow("ip", 2, 1000, 10));
        assertFalse(limiter.allow("ip", 2, 1000, 20));
        assertTrue(limiter.allow("ip", 2, 1000, 1500));   // window moved on
    }

    @Test void keysAreIndependent() {
        RateLimiter limiter = new RateLimiter();
        assertTrue(limiter.allow("a", 1, 1000, 0));
        assertTrue(limiter.allow("b", 1, 1000, 0));
    }

    @Test void filterReturns429AfterTheLoginLimit() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(TestProps.withAuthLimit(2));
        int[] statuses = new int[3];
        for (int i = 0; i < 3; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("10.1.1.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            statuses[i] = res.getStatus();
        }
        assertEquals(200, statuses[0]);
        assertEquals(200, statuses[1]);
        assertEquals(429, statuses[2]);
    }

    @Test void filterIgnoresOtherEndpointsAndMethods() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(TestProps.withAuthLimit(1));
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/cards");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertEquals(200, res.getStatus());
        }
    }
}
