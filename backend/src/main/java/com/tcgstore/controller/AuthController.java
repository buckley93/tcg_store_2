package com.tcgstore.controller;

import com.tcgstore.dto.AuthDto;
import com.tcgstore.service.AuthService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth = auth; }

    @PostMapping("/register") public AuthDto.TokenResponse register(@Valid @RequestBody AuthDto.Register r) { return auth.register(r); }
    @PostMapping("/login") public AuthDto.TokenResponse login(@Valid @RequestBody AuthDto.Login r) { return auth.login(r); }

    @PostMapping("/verify-email")
    public Map<String, String> verify(@Valid @RequestBody AuthDto.VerifyEmail r) { auth.verifyEmail(r.token()); return Map.of("status", "verified"); }

    /** Same response whether or not the email has an account. */
    @PostMapping("/forgot-password")
    public Map<String, String> forgot(@Valid @RequestBody AuthDto.ForgotPassword r) {
        auth.forgotPassword(r.email());
        return Map.of("status", "If that email has an account, a reset link is on its way.");
    }

    @PostMapping("/reset-password")
    public Map<String, String> reset(@Valid @RequestBody AuthDto.ResetPassword r) { auth.resetPassword(r.token(), r.newPassword()); return Map.of("status", "password changed"); }
}
