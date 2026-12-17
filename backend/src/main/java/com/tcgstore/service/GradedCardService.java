package com.tcgstore.service;

import com.tcgstore.dto.GradedCardDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.GradedCard;
import com.tcgstore.model.GradingCompany;
import com.tcgstore.repository.GradedCardRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GradedCardService {
    private final GradedCardRepository repo;
    private final PriceChartingService priceCharting;

    public GradedCardService(GradedCardRepository repo, PriceChartingService priceCharting) {
        this.repo = repo; this.priceCharting = priceCharting;
    }

    public List<GradedCardDto.View> listAvailable(String q, String set) {
        return repo.searchAvailable(q == null ? "" : q.trim(), set == null ? "" : set.trim()).stream().map(GradedCardService::toView).toList();
    }

    public List<com.tcgstore.dto.InventoryDto.SetCount> sets() {
        return repo.countAvailableBySet().stream().map(o -> new com.tcgstore.dto.InventoryDto.SetCount((String) o[0], (Long) o[1])).toList();
    }
    public List<GradedCardDto.View> listAll() { return repo.findAll().stream().map(GradedCardService::toView).toList(); }

    @Transactional
    public GradedCardDto.View create(GradedCardDto.Request r) {
        validate(r);
        if (repo.existsByCompanyAndCertNumber(r.company(), r.certNumber().trim()))
            throw new ApiException(HttpStatus.CONFLICT, "That cert number is already listed");
        return toView(repo.save(apply(new GradedCard(), r, resolvePrice(r))));
    }

    @Transactional
    public GradedCardDto.View update(Long id, GradedCardDto.Request r) {
        validate(r);
        GradedCard g = repo.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Graded card not found"));
        return toView(apply(g, r, resolvePrice(r)));
    }

    @Transactional
    public void delete(Long id) { repo.deleteById(id); }

    /** What PriceCharting says this grade is worth, for the admin form. */
    public GradedCardDto.Suggestion suggestion(String priceChartingId, GradingCompany company, BigDecimal grade, boolean blackLabel) {
        return priceCharting.suggestedPrice(priceChartingId, company, grade, blackLabel)
                .map(s -> new GradedCardDto.Suggestion(s.marketValue(), s.suggestedPrice()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PriceCharting has no value for that grade yet"));
    }

    private BigDecimal resolvePrice(GradedCardDto.Request r) {
        if (r.autoPrice()) {
            if (r.priceChartingId() == null || r.priceChartingId().isBlank())
                throw new ApiException(HttpStatus.BAD_REQUEST, "Pick the card from the PriceCharting search to use automatic pricing");
            return priceCharting.suggestedPrice(r.priceChartingId().trim(), r.company(), r.grade(), r.blackLabel())
                    .map(PriceChartingService.Suggestion::suggestedPrice)
                    .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "PriceCharting has no value for that grade yet. Enter a price by hand instead."));
        }
        if (r.price() == null || r.price().compareTo(new BigDecimal("0.01")) < 0) throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a price");
        return r.price();
    }

    private void validate(GradedCardDto.Request r) {
        // grades are whole or half numbers (BGS uses halves)
        if (r.grade().multiply(BigDecimal.valueOf(2)).remainder(BigDecimal.ONE).signum() != 0)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Grade must be a whole or half number (e.g. 9 or 9.5)");
        if (r.blackLabel() && !(r.company() == GradingCompany.BGS && r.grade().compareTo(BigDecimal.TEN) == 0))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Black Label only applies to a BGS 10");
    }

    private GradedCard apply(GradedCard g, GradedCardDto.Request r, BigDecimal price) {
        g.setName(r.name()); g.setSetName(r.setName()); g.setCardNumber(r.cardNumber()); g.setImageUrl(r.imageUrl());
        g.setCompany(r.company()); g.setCertNumber(r.certNumber().trim()); g.setGrade(r.grade());
        g.setBlackLabel(r.blackLabel()); g.setPrice(price);
        g.setPriceChartingId(r.priceChartingId() == null || r.priceChartingId().isBlank() ? null : r.priceChartingId().trim());
        g.setAutoPrice(r.autoPrice());
        if (r.autoPrice()) g.setPriceUpdatedAt(Instant.now());
        return g;
    }

    static GradedCardDto.View toView(GradedCard g) {
        return new GradedCardDto.View(g.getId(), g.getName(), g.getSetName(), g.getCardNumber(), g.getImageUrl(), g.getCompany(),
                g.getCertNumber(), g.getGrade(), g.isBlackLabel(), g.getPrice(), g.isSold(),
                g.getPriceChartingId(), g.isAutoPrice(), g.getPriceUpdatedAt());
    }
}
