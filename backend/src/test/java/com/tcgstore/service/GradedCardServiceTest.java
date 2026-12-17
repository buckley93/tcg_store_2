package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tcgstore.dto.GradedCardDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.GradingCompany;
import com.tcgstore.repository.GradedCardRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class GradedCardServiceTest {
    private GradedCardRepository repo;
    private PriceChartingService pc;
    private GradedCardService service;

    @BeforeEach void setUp() {
        repo = mock(GradedCardRepository.class);
        pc = mock(PriceChartingService.class);
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        service = new GradedCardService(repo, pc);
    }

    private GradedCardDto.Request req(GradingCompany c, String grade, boolean black) {
        return new GradedCardDto.Request("Charizard", "Base Set", "4", null, c, "12345678", new BigDecimal(grade), black,
                new BigDecimal("999.00"), null, false);
    }

    private GradedCardDto.Request auto(String pcId, GradingCompany c, String grade) {
        return new GradedCardDto.Request("Charizard", "Base Set", "4", null, c, "555", new BigDecimal(grade), false, null, pcId, true);
    }

    @Test void blackLabelIsAllowedOnABgs10() {
        assertTrue(service.create(req(GradingCompany.BGS, "10", true)).blackLabel());
    }

    @Test void blackLabelIsRejectedOnPsa() {
        ApiException e = assertThrows(ApiException.class, () -> service.create(req(GradingCompany.PSA, "10", true)));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
    }

    @Test void blackLabelIsRejectedOnABgs95() {
        assertThrows(ApiException.class, () -> service.create(req(GradingCompany.BGS, "9.5", true)));
    }

    @Test void halfGradesAreAcceptedButOtherFractionsAreNot() {
        assertDoesNotThrow(() -> service.create(req(GradingCompany.BGS, "9.5", false)));
        assertThrows(ApiException.class, () -> service.create(req(GradingCompany.BGS, "9.3", false)));
    }

    @Test void duplicateCertNumbersAreRejected() {
        when(repo.existsByCompanyAndCertNumber(GradingCompany.PSA, "12345678")).thenReturn(true);
        ApiException e = assertThrows(ApiException.class, () -> service.create(req(GradingCompany.PSA, "9", false)));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    // ---------- pricing
    @Test void aHandPricedSlabNeedsAPrice() {
        GradedCardDto.Request noPrice = new GradedCardDto.Request("Mew", null, null, null, GradingCompany.PSA, "1", BigDecimal.TEN, false, null, null, false);
        ApiException e = assertThrows(ApiException.class, () -> service.create(noPrice));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        verifyNoInteractions(pc);
    }

    @Test void autoPricingTakesThePriceChartingPriceWithMarkupAndRemembersTheLink() {
        when(pc.suggestedPrice("6910", GradingCompany.PSA, BigDecimal.TEN, false))
                .thenReturn(Optional.of(new PriceChartingService.Suggestion(new BigDecimal("100.00"), new BigDecimal("110.00"))));
        GradedCardDto.View v = service.create(auto("6910", GradingCompany.PSA, "10"));
        assertEquals(0, new BigDecimal("110.00").compareTo(v.price()));
        assertTrue(v.autoPrice());
        assertEquals("6910", v.priceChartingId());
        assertNotNull(v.priceUpdatedAt());
    }

    @Test void autoPricingNeedsALinkedPriceChartingCard() {
        ApiException e = assertThrows(ApiException.class, () -> service.create(auto(" ", GradingCompany.PSA, "10")));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
    }

    @Test void autoPricingFailsClearlyWhenPriceChartingHasNoValueForThatGrade() {
        when(pc.suggestedPrice(any(), any(), any(), anyBoolean())).thenReturn(Optional.empty());
        ApiException e = assertThrows(ApiException.class, () -> service.create(auto("6910", GradingCompany.TAG, "10")));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, e.getStatus());
    }
}
