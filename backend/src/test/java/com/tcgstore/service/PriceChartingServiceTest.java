package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tcgstore.TestProps;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.GradingCompany;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PriceChartingServiceTest {
    // A /api/product response for a card, prices in pennies (PriceCharting's format)
    private static final String CARD = """
        {"status":"success","id":"6910","product-name":"Charizard #4","console-name":"Pokemon Base Set","tcg-id":"42360",
         "loose-price":30000,"cib-price":50000,"new-price":90000,"graded-price":250000,"box-only-price":400000,
         "manual-only-price":3000000,"bgs-10-price":4500000,"condition-20-price":19500000,"condition-21-price":0,
         "condition-16-price":15000}
        """;

    private JsonNode card() throws Exception { return new ObjectMapper().readTree(CARD); }
    private Object price(GradingCompany c, String grade, boolean black) throws Exception {
        return PriceChartingService.priceFor(card(), c, new BigDecimal(grade), black).map(BigDecimal::toPlainString).orElse(null);
    }

    @Test void psa10UsesTheManualOnlyField() throws Exception { assertEquals("30000.00", price(GradingCompany.PSA, "10", false)); }
    @Test void bgs10UsesItsOwnField() throws Exception { assertEquals("45000.00", price(GradingCompany.BGS, "10", false)); }
    @Test void bgs10BlackLabelUsesTheBlackLabelField() throws Exception { assertEquals("195000.00", price(GradingCompany.BGS, "10", true)); }
    @Test void grade95UsesTheBoxOnlyField() throws Exception { assertEquals("4000.00", price(GradingCompany.BGS, "9.5", false)); }
    @Test void grade9IsTheSameForEveryGrader() throws Exception {
        assertEquals("2500.00", price(GradingCompany.PSA, "9", false));
        assertEquals("2500.00", price(GradingCompany.BGS, "9", false));
        assertEquals("2500.00", price(GradingCompany.TAG, "9", false));
    }
    @Test void halfGradesShareThePriceOfTheWholeGradeBelow() throws Exception {
        assertEquals("900.00", price(GradingCompany.BGS, "8.5", false));
        assertEquals("500.00", price(GradingCompany.BGS, "7.5", false));
    }
    @Test void lowGradesHaveTheirOwnFields() throws Exception { assertEquals("150.00", price(GradingCompany.PSA, "6", false)); }

    @Test void aZeroPriceMeansNoDataNotAFreeCard() throws Exception { assertNull(price(GradingCompany.TAG, "10", false)); }
    @Test void aMissingFieldMeansNoData() throws Exception { assertNull(price(GradingCompany.PSA, "5", false)); }
    @Test void gradesPriceChartingDoesNotTrackGiveNoPrice() throws Exception { assertNull(price(GradingCompany.PSA, "6.5", false)); }

    @Test void productNamesAreSplitIntoNameAndNumber() {
        assertArrayEquals(new String[] { "Charizard", "4" }, PriceChartingService.splitName("Charizard #4"));
        assertArrayEquals(new String[] { "Mew ex", "232/091" }, PriceChartingService.splitName("Mew ex #232/091"));
        assertArrayEquals(new String[] { "Pikachu", null }, PriceChartingService.splitName("Pikachu"));
    }

    @Test void cardNumbersFromDifferentSourcesCompareEqual() {
        assertEquals("4", PriceChartingService.normNumber("004/102"));
        assertEquals("4", PriceChartingService.normNumber("4"));
        assertEquals("swsh001", PriceChartingService.normNumber("SWSH001"));
        assertEquals("0", PriceChartingService.normNumber("0"));
        assertEquals("", PriceChartingService.normNumber(null));
    }

    @Test void setNamesFromDifferentSourcesCompareEqual() {
        assertEquals("baseset", PriceChartingService.normSet("Pokemon Base Set"));
        assertEquals("baseset", PriceChartingService.normSet("Base Set"));
        assertEquals("scarletviolet151", PriceChartingService.normSet("Scarlet & Violet 151"));
        assertEquals("", PriceChartingService.normSet(null));
    }

    @Test void imagesComeFromTheTcgplayerId() {
        assertEquals("https://product-images.tcgplayer.com/fit-in/437x610/42360.jpg", PriceChartingService.imageFor("42360"));
        assertNull(PriceChartingService.imageFor(null));
    }

    @Test void searchingWithoutAnApiKeyExplainsWhatToDo() {
        var props = new com.tcgstore.config.AppProperties("x".repeat(40), 60, "k", "http://localhost", "o@t.com", "n@t.com", "http://localhost",
                "", "", 30, new com.tcgstore.config.AppProperties.Security(3, 15, 100), 7,
                TestProps.props().stripe(), TestProps.props().priceTracker(),
                new com.tcgstore.config.AppProperties.PriceCharting("", "https://example.invalid", BigDecimal.ONE),
                TestProps.props().pricing(), TestProps.props().catalog(), TestProps.props().tax(), TestProps.props().shipping(), TestProps.props().resilience());
        PriceChartingService svc = new PriceChartingService(props);
        assertFalse(svc.enabled());
        ApiException e = assertThrows(ApiException.class, () -> svc.search("charizard"));
        assertTrue(e.getMessage().contains("PRICECHARTING_API_KEY"));
    }
}
