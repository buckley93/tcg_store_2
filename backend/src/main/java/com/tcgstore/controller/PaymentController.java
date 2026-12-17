package com.tcgstore.controller;

import com.tcgstore.dto.PaymentDto;
import com.tcgstore.service.PaymentService;
import com.tcgstore.service.UserService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Saved cards. Raw card numbers are collected by Stripe Elements in the browser, never by this API. */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService payments;
    private final UserService users;
    public PaymentController(PaymentService payments, UserService users) { this.payments = payments; this.users = users; }

    private Long uid(Jwt jwt) { return Long.valueOf(jwt.getSubject()); }

    @PostMapping("/setup-intent")
    public PaymentDto.SetupIntentResponse setupIntent(@AuthenticationPrincipal Jwt jwt) { return payments.createSetupIntent(users.require(uid(jwt))); }

    @PostMapping("/methods/sync")
    public List<PaymentDto.MethodResponse> sync(@AuthenticationPrincipal Jwt jwt) { return payments.sync(users.require(uid(jwt))); }

    @GetMapping("/methods")
    public List<PaymentDto.MethodResponse> list(@AuthenticationPrincipal Jwt jwt) { return payments.list(uid(jwt)); }

    @DeleteMapping("/methods/{id}")
    public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) { payments.remove(uid(jwt), id); }
}
