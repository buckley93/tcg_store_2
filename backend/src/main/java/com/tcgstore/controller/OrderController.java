package com.tcgstore.controller;

import com.tcgstore.dto.OrderDto;
import com.tcgstore.service.OrderService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class OrderController {
    private final OrderService orders;
    public OrderController(OrderService orders) { this.orders = orders; }

    private Long uid(Jwt jwt) { return Long.valueOf(jwt.getSubject()); }

    @PostMapping("/api/orders/checkout")
    public OrderDto.CheckoutResponse checkout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OrderDto.CheckoutRequest r) { return orders.checkout(uid(jwt), r); }

    @PostMapping("/api/orders/quote")
    public OrderDto.QuoteResponse quote(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OrderDto.QuoteRequest r) { return orders.quote(uid(jwt), r); }

    @GetMapping("/api/orders") public List<OrderDto.View> mine(@AuthenticationPrincipal Jwt jwt) { return orders.mine(uid(jwt)); }
    @GetMapping("/api/orders/{id}") public OrderDto.View one(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) { return orders.mine(uid(jwt), id); }

    @PostMapping("/api/orders/{id}/return-request")
    public Map<String, String> returnRequest(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody OrderDto.ReturnRequest r) {
        orders.requestReturn(uid(jwt), id, r.reason());
        return Map.of("status", "received");
    }

    // ---- admin
    @GetMapping("/api/admin/orders") public List<OrderDto.View> all() { return orders.all(); }
    @PostMapping("/api/admin/orders/{id}/refund") public OrderDto.View refund(@PathVariable Long id, @RequestBody OrderDto.RefundRequest r) { return orders.refund(id, r); }
    @PostMapping("/api/admin/orders/{id}/ship") public OrderDto.View ship(@PathVariable Long id, @RequestBody OrderDto.ShipRequest r) { return orders.ship(id, r); }
}
