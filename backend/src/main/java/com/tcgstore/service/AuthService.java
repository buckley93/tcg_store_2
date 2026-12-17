package com.tcgstore.service;

import com.tcgstore.config.AppProperties;
import com.tcgstore.dto.AuthDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.AuthTokenType;
import com.tcgstore.model.Role;
import com.tcgstore.model.User;
import com.tcgstore.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final AuthTokenService authTokens;
    private final EmailService email;
    private final AppProperties props;
    private final String dummyHash;   // compared against when the email is unknown, so timing doesn't reveal which emails exist

    public AuthService(UserRepository users, PasswordEncoder encoder, TokenService tokens, AuthTokenService authTokens,
                       EmailService email, AppProperties props) {
        this.users = users; this.encoder = encoder; this.tokens = tokens; this.authTokens = authTokens;
        this.email = email; this.props = props;
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    public AuthDto.TokenResponse register(AuthDto.Register r) {
        if (users.existsByEmailIgnoreCase(r.email())) throw new ApiException(HttpStatus.CONFLICT, "An account with that email already exists");
        User u = new User();
        u.setEmail(r.email().toLowerCase().trim());
        u.setPasswordHash(encoder.encode(r.password()));   // BCrypt hash; the plain password is never stored
        u.setFirstName(r.firstName());
        u.setLastName(r.lastName());
        u.setRole(Role.CUSTOMER);
        u = users.save(u);
        sendVerification(u);
        return respond(u);
    }

    public AuthDto.TokenResponse login(AuthDto.Login r) {
        User u = users.findByEmailIgnoreCase(r.email().trim()).orElse(null);
        if (u != null && u.getLockedUntil() != null && u.getLockedUntil().isAfter(Instant.now()))
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts. Please try again in a few minutes or reset your password.");
        boolean ok = encoder.matches(r.password(), u == null ? dummyHash : u.getPasswordHash()) && u != null;
        if (!ok) {
            if (u != null) recordFailure(u);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Incorrect email or password");
        }
        if (u.getFailedLoginAttempts() > 0 || u.getLockedUntil() != null) {
            u.setFailedLoginAttempts(0); u.setLockedUntil(null);
            u = users.save(u);
        }
        return respond(u);
    }

    private void recordFailure(User u) {
        int n = u.getFailedLoginAttempts() + 1;
        if (n >= props.security().maxFailedLogins()) {
            u.setLockedUntil(Instant.now().plus(props.security().lockoutMinutes(), ChronoUnit.MINUTES));
            n = 0;
        }
        u.setFailedLoginAttempts(n);
        users.save(u);
    }

    public void verifyEmail(String token) {
        Long id = authTokens.consume(token, AuthTokenType.VERIFY_EMAIL);
        User u = users.findById(id).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "This link is invalid or has expired"));
        u.setEmailVerified(true);
        users.save(u);
    }

    public void resendVerification(Long userId) {
        User u = users.findById(userId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        if (!u.isEmailVerified()) sendVerification(u);
    }

    /** Always succeeds from the caller's point of view, so it can't be used to discover which emails have accounts. */
    public void forgotPassword(String emailAddress) {
        users.findByEmailIgnoreCase(emailAddress.trim()).ifPresent(u -> {
            String raw = authTokens.create(u.getId(), AuthTokenType.PASSWORD_RESET, Duration.ofHours(1));
            email.sendPasswordReset(u.getEmail(), props.frontendUrl() + "/reset?token=" + raw);
        });
    }

    public void resetPassword(String token, String newPassword) {
        Long id = authTokens.consume(token, AuthTokenType.PASSWORD_RESET);
        User u = users.findById(id).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "This link is invalid or has expired"));
        u.setPasswordHash(encoder.encode(newPassword));
        u.setFailedLoginAttempts(0);
        u.setLockedUntil(null);
        u.setEmailVerified(true);   // they just proved they control the mailbox
        users.save(u);
        email.sendPasswordChanged(u.getEmail());
    }

    private void sendVerification(User u) {
        String raw = authTokens.create(u.getId(), AuthTokenType.VERIFY_EMAIL, Duration.ofHours(24));
        email.sendVerification(u.getEmail(), props.frontendUrl() + "/verify?token=" + raw);
    }

    private AuthDto.TokenResponse respond(User u) {
        return new AuthDto.TokenResponse(tokens.issue(u), "Bearer", tokens.ttlSeconds(), UserService.toProfile(u));
    }
}
