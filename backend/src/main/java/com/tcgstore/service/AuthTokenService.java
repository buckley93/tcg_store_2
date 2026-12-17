package com.tcgstore.service;

import com.tcgstore.exception.ApiException;
import com.tcgstore.model.AuthToken;
import com.tcgstore.model.AuthTokenType;
import com.tcgstore.repository.AuthTokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates and redeems the one-time links emailed for "verify your email" and "reset your password". */
@Service
public class AuthTokenService {
    private final AuthTokenRepository repo;
    private final SecureRandom random = new SecureRandom();

    public AuthTokenService(AuthTokenRepository repo) { this.repo = repo; }

    /** @return the raw token to put in the emailed link (only its hash is stored) */
    @Transactional
    public String create(Long userId, AuthTokenType type, Duration ttl) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        AuthToken t = new AuthToken();
        t.setUserId(userId); t.setType(type); t.setTokenHash(hash(raw)); t.setExpiresAt(Instant.now().plus(ttl));
        repo.save(t);
        return raw;
    }

    /** Marks the token used and returns its user id. Fails if unknown, used or expired. */
    @Transactional
    public Long consume(String raw, AuthTokenType type) {
        AuthToken t = repo.findByTokenHashAndType(hash(raw == null ? "" : raw), type)
                .filter(x -> x.getUsedAt() == null && x.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "This link is invalid or has expired"));
        t.setUsedAt(Instant.now());
        return t.getUserId();
    }

    static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
