package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.tcgstore.TestProps;
import com.tcgstore.dto.AuthDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.AuthTokenType;
import com.tcgstore.model.User;
import com.tcgstore.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AuthServiceTest {
    private UserRepository users;
    private TokenService tokens;
    private AuthTokenService authTokens;
    private EmailService email;
    private BCryptPasswordEncoder encoder;
    private AuthService auth;
    private User user;

    @BeforeEach void setUp() {
        users = mock(UserRepository.class);
        tokens = mock(TokenService.class);
        authTokens = mock(AuthTokenService.class);
        email = mock(EmailService.class);
        encoder = new BCryptPasswordEncoder(4);   // cheap cost for tests
        auth = new AuthService(users, encoder, tokens, authTokens, email, TestProps.props());

        user = new User();
        user.setId(1L); user.setEmail("a@test.com"); user.setPasswordHash(encoder.encode("correct-password"));
        when(users.findByEmailIgnoreCase("a@test.com")).thenReturn(Optional.of(user));
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        when(tokens.issue(any())).thenReturn("jwt");
    }

    private void tryLogin(String password) {
        try { auth.login(new AuthDto.Login("a@test.com", password)); } catch (ApiException ignored) { }
    }

    @Test void correctPasswordLogsIn() {
        assertEquals("jwt", auth.login(new AuthDto.Login("a@test.com", "correct-password")).accessToken());
    }

    @Test void wrongPasswordAndUnknownEmailLookIdentical() {
        ApiException wrong = assertThrows(ApiException.class, () -> auth.login(new AuthDto.Login("a@test.com", "nope")));
        ApiException unknown = assertThrows(ApiException.class, () -> auth.login(new AuthDto.Login("ghost@test.com", "nope")));
        assertEquals(HttpStatus.UNAUTHORIZED, wrong.getStatus());
        assertEquals(wrong.getMessage(), unknown.getMessage());
    }

    @Test void accountLocksAfterTooManyFailuresEvenForTheRightPassword() {
        for (int i = 0; i < 3; i++) tryLogin("wrong");   // test config locks at 3
        assertNotNull(user.getLockedUntil());
        ApiException e = assertThrows(ApiException.class, () -> auth.login(new AuthDto.Login("a@test.com", "correct-password")));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
    }

    @Test void successfulLoginClearsPreviousFailures() {
        tryLogin("wrong"); tryLogin("wrong");
        assertEquals(2, user.getFailedLoginAttempts());
        auth.login(new AuthDto.Login("a@test.com", "correct-password"));
        assertEquals(0, user.getFailedLoginAttempts());
    }

    @Test void anExpiredLockAllowsLoginAgain() {
        user.setLockedUntil(Instant.now().minusSeconds(5));
        assertDoesNotThrow(() -> auth.login(new AuthDto.Login("a@test.com", "correct-password")));
        assertNull(user.getLockedUntil());
    }

    @Test void registrationCreatesAnUnverifiedUserAndSendsAVerificationEmail() {
        when(users.existsByEmailIgnoreCase("new@test.com")).thenReturn(false);
        when(authTokens.create(any(), eq(AuthTokenType.VERIFY_EMAIL), any())).thenReturn("tok123");
        auth.register(new AuthDto.Register("new@test.com", "password123", "N", "U", true));
        verify(email).sendVerification(eq("new@test.com"), contains("/verify?token=tok123"));
        verify(users).save(argThat(u -> !u.isEmailVerified() && !u.getPasswordHash().equals("password123")));
    }

    @Test void forgotPasswordForAnUnknownEmailDoesNothingAndDoesNotFail() {
        assertDoesNotThrow(() -> auth.forgotPassword("ghost@test.com"));
        verifyNoInteractions(email);
    }

    @Test void forgotPasswordForAKnownEmailSendsAResetLink() {
        when(authTokens.create(eq(1L), eq(AuthTokenType.PASSWORD_RESET), any())).thenReturn("resettok");
        auth.forgotPassword("a@test.com");
        verify(email).sendPasswordReset(eq("a@test.com"), contains("/reset?token=resettok"));
    }

    @Test void resettingChangesThePasswordUnlocksTheAccountAndNotifiesTheOwner() {
        user.setLockedUntil(Instant.now().plusSeconds(600));
        when(authTokens.consume("resettok", AuthTokenType.PASSWORD_RESET)).thenReturn(1L);
        when(users.findById(1L)).thenReturn(Optional.of(user));
        auth.resetPassword("resettok", "brand-new-password");
        assertTrue(encoder.matches("brand-new-password", user.getPasswordHash()));
        assertNull(user.getLockedUntil());
        verify(email).sendPasswordChanged("a@test.com");
    }

    @Test void verifyingMarksTheEmailVerified() {
        when(authTokens.consume("vtok", AuthTokenType.VERIFY_EMAIL)).thenReturn(1L);
        when(users.findById(1L)).thenReturn(Optional.of(user));
        auth.verifyEmail("vtok");
        assertTrue(user.isEmailVerified());
    }
}
