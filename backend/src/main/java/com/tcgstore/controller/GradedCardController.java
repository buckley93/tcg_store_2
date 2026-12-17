package com.tcgstore.controller;

import com.tcgstore.dto.GradedCardDto;
import com.tcgstore.service.GradedCardService;
import jakarta.validation.Valid;
import com.tcgstore.model.GradingCompany;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
public class GradedCardController {
    private final GradedCardService graded;
    public GradedCardController(GradedCardService graded) { this.graded = graded; }

    @GetMapping("/api/graded")
    public List<GradedCardDto.View> list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String set) { return graded.listAvailable(q, set); }

    @GetMapping("/api/graded/sets")
    public List<com.tcgstore.dto.InventoryDto.SetCount> sets() { return graded.sets(); }
    @GetMapping("/api/admin/graded") public List<GradedCardDto.View> listAll() { return graded.listAll(); }
    @GetMapping("/api/admin/graded/suggestion")
    public GradedCardDto.Suggestion suggestion(@RequestParam String priceChartingId, @RequestParam GradingCompany company,
                                               @RequestParam BigDecimal grade, @RequestParam(defaultValue = "false") boolean blackLabel) {
        return graded.suggestion(priceChartingId, company, grade, blackLabel);
    }
    @PostMapping("/api/admin/graded") public GradedCardDto.View create(@Valid @RequestBody GradedCardDto.Request r) { return graded.create(r); }
    @PutMapping("/api/admin/graded/{id}") public GradedCardDto.View update(@PathVariable Long id, @Valid @RequestBody GradedCardDto.Request r) { return graded.update(id, r); }
    @DeleteMapping("/api/admin/graded/{id}") public void delete(@PathVariable Long id) { graded.delete(id); }
}
