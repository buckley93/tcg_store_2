package com.tcgstore.controller;

import com.tcgstore.dto.MerchDto;
import com.tcgstore.service.MerchService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
public class MerchController {
    private final MerchService merch;
    public MerchController(MerchService merch) { this.merch = merch; }

    @GetMapping("/api/merch") public List<MerchDto.View> list() { return merch.listAvailable(); }
    @GetMapping("/api/admin/merch") public List<MerchDto.View> listAll() { return merch.listAll(); }
    @PostMapping("/api/admin/merch") public MerchDto.View create(@Valid @RequestBody MerchDto.Request r) { return merch.create(r); }
    @PutMapping("/api/admin/merch/{id}") public MerchDto.View update(@PathVariable Long id, @Valid @RequestBody MerchDto.Request r) { return merch.update(id, r); }
    @DeleteMapping("/api/admin/merch/{id}") public void delete(@PathVariable Long id) { merch.delete(id); }
}
