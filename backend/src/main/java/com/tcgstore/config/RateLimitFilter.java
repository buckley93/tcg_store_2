package com.tcgstore.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Per-IP request limits on the endpoints attackers hammer (login, sign-up, reset) and the ones that cost money (rates). */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private static final long WINDOW = 60_000;
    private static final Set<String> AUTH_PATHS = Set.of("/api/auth/login", "/api/auth/register", "/api/auth/forgot-password",
            "/api/auth/reset-password", "/api/auth/verify-email");
    private final RateLimiter limiter = new RateLimiter();
    private final int authLimit;

    public RateLimitFilter(AppProperties props) { this.authLimit = props.security().authRequestsPerMinute(); }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String path = req.getRequestURI();
        if ("POST".equals(req.getMethod())) {
            int max = AUTH_PATHS.contains(path) ? authLimit : path.equals("/api/shipping/rates") ? 20 : path.equals("/api/orders/quote") ? 30 : -1;
            if (max > 0 && !limiter.allow(req.getRemoteAddr() + "|" + path, max, WINDOW)) {
                res.setStatus(429);
                res.setHeader("Retry-After", "60");
                res.setContentType("application/json");
                res.getWriter().write("{\"error\":\"Too many requests. Please wait a minute and try again.\"}");
                return;
            }
        }
        chain.doFilter(req, res);
    }

    @Scheduled(fixedDelay = 300_000)
    void cleanup() { limiter.cleanup(WINDOW); }
}
