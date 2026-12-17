package com.tcgstore.controller;

import com.tcgstore.dto.CartDto;
import com.tcgstore.dto.ShippingDto;
import com.tcgstore.model.ItemType;
import com.tcgstore.service.CartService;
import com.tcgstore.service.ShippingService;
import jakarta.validation.Valid;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shipping")
public class ShippingController {
    private final ShippingService shipping;
    private final CartService carts;
    public ShippingController(ShippingService shipping, CartService carts) { this.shipping = shipping; this.carts = carts; }

    /** Live carrier rates for the signed-in user's cart and the given address. */
    @PostMapping("/rates")
    public List<ShippingDto.RateOption> rates(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ShippingDto.RateRequest r) {
        CartDto.View cart = carts.view(Long.valueOf(jwt.getSubject()));
        Map<ItemType, Integer> qty = new EnumMap<>(ItemType.class);
        cart.lines().forEach(l -> qty.merge(l.itemType(), l.quantity(), Integer::sum));
        return shipping.quote(r.address(), qty);
    }
}
