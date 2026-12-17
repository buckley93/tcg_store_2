package com.tcgstore.controller;

import com.tcgstore.dto.UserDto;
import com.tcgstore.service.AuthService;
import com.tcgstore.service.UserService;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me")
public class UserController {
    private final UserService users;
    private final AuthService auth;
    public UserController(UserService users, AuthService auth) { this.users = users; this.auth = auth; }

    @GetMapping public UserDto.Profile me(@AuthenticationPrincipal Jwt jwt) { return users.profile(Long.valueOf(jwt.getSubject())); }

    @PostMapping("/resend-verification")
    public Map<String, String> resend(@AuthenticationPrincipal Jwt jwt) { auth.resendVerification(Long.valueOf(jwt.getSubject())); return Map.of("status", "sent"); }
}
