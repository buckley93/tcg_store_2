package com.tcgstore.controller;

import com.tcgstore.dto.AddressDto;
import com.tcgstore.service.AddressService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me/address")
public class AddressController {
    private final AddressService addresses;
    public AddressController(AddressService addresses) { this.addresses = addresses; }

    @GetMapping
    public ResponseEntity<AddressDto.Response> get(@AuthenticationPrincipal Jwt jwt) {
        return addresses.find(Long.valueOf(jwt.getSubject())).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @PutMapping
    public AddressDto.Response save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddressDto.Request r) {
        return addresses.save(Long.valueOf(jwt.getSubject()), r);
    }
}
