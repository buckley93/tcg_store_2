package com.tcgstore.controller;

import com.tcgstore.dto.CartDto;
import com.tcgstore.service.CartService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
public class CartController {
    private final CartService cart;
    public CartController(CartService cart) { this.cart = cart; }

    private Long uid(Jwt jwt) { return Long.valueOf(jwt.getSubject()); }

    @GetMapping public CartDto.View get(@AuthenticationPrincipal Jwt jwt) { return cart.view(uid(jwt)); }
    @PostMapping("/items") public CartDto.View add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CartDto.AddRequest r) { return cart.add(uid(jwt), r); }
    @PatchMapping("/items/{id}") public CartDto.View setQuantity(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody CartDto.QuantityRequest r) { return cart.setQuantity(uid(jwt), id, r.quantity()); }
    @DeleteMapping("/items/{id}") public CartDto.View remove(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) { return cart.setQuantity(uid(jwt), id, 0); }
}
