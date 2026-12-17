package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tcgstore.dto.InventoryDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.CardCondition;
import com.tcgstore.model.CardInventory;
import com.tcgstore.repository.CardInventoryRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class InventoryServiceTest {
    private CardInventoryRepository repo;
    private PriceTrackerService prices;
    private InventoryService service;

    @BeforeEach void setUp() {
        repo = mock(CardInventoryRepository.class);
        prices = mock(PriceTrackerService.class);
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        service = new InventoryService(repo, prices);
    }

    private CardInventory row(int qty) {
        CardInventory c = new CardInventory();
        c.setTcgPlayerId("42360"); c.setName("Charizard"); c.setVariant("auto"); c.setCondition(CardCondition.NM);
        c.setPrice(new BigDecimal("300.00")); c.setQuantity(qty);
        return c;
    }

    private InventoryDto.Adjust adjust(CardCondition cond, int delta, String name, BigDecimal price) {
        return new InventoryDto.Adjust("42360", cond, delta, name, "Base Set", "4", "https://img/42360.jpg", price);
    }

    @Test void plusOneAddsToAnExistingCondition() {
        CardInventory c = row(2);
        when(repo.lockByKey("42360", "auto", CardCondition.NM)).thenReturn(Optional.of(c));
        assertEquals(3, service.adjust(adjust(CardCondition.NM, 1, "Charizard", null)).quantity());
    }

    @Test void minusNeverGoesBelowZero() {
        CardInventory c = row(1);
        when(repo.lockByKey("42360", "auto", CardCondition.NM)).thenReturn(Optional.of(c));
        assertEquals(0, service.adjust(adjust(CardCondition.NM, -5, "Charizard", null)).quantity());
    }

    @Test void theFirstPlusCreatesTheRowUsingTheSearchResultAndTheProvidersPriceForThatCondition() {
        when(repo.lockByKey(any(), any(), any())).thenReturn(Optional.empty());
        when(prices.priceFor("42360", "auto", CardCondition.LP)).thenReturn(Optional.of(new BigDecimal("250.00")));
        InventoryDto.View v = service.adjust(adjust(CardCondition.LP, 2, "Charizard", null));
        assertEquals(2, v.quantity());
        assertEquals("Charizard", v.name());
        assertEquals("Base Set", v.setName());
        assertEquals(0, new BigDecimal("250.00").compareTo(v.price()));
        assertFalse(v.priceLocked());
        verify(prices, never()).fetchMeta(any());   // no extra provider call (it bills per request)
    }

    @Test void withoutNameDetailsTheCardIsLookedUp() {
        when(repo.lockByKey(any(), any(), any())).thenReturn(Optional.empty());
        when(prices.fetchMeta("42360")).thenReturn(Optional.of(new PriceTrackerService.CardMeta("42360", "Charizard", "Base Set", "4", "img")));
        when(prices.priceFor(any(), any(), any())).thenReturn(Optional.of(BigDecimal.TEN));
        assertEquals("Charizard", service.adjust(adjust(CardCondition.NM, 1, null, null)).name());
    }

    @Test void youCannotRemoveSomethingYouDoNotStock() {
        when(repo.lockByKey(any(), any(), any())).thenReturn(Optional.empty());
        ApiException e = assertThrows(ApiException.class, () -> service.adjust(adjust(CardCondition.MP, -1, "Charizard", null)));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    @Test void whenThereIsNoMarketPriceItAsksForOneAndAcceptsOneThatThenStaysLocked() {
        when(repo.lockByKey(any(), any(), any())).thenReturn(Optional.empty());
        when(prices.priceFor(any(), any(), any())).thenReturn(Optional.empty());
        ApiException e = assertThrows(ApiException.class, () -> service.adjust(adjust(CardCondition.DMG, 1, "Charizard", null)));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, e.getStatus());
        assertTrue(e.getMessage().contains("Enter a price manually"));   // the admin screen keys off this wording

        InventoryDto.View v = service.adjust(adjust(CardCondition.DMG, 1, "Charizard", new BigDecimal("99.00")));
        assertEquals(0, new BigDecimal("99.00").compareTo(v.price()));
        assertTrue(v.priceLocked());
    }

    @Test void adjustingByZeroIsRejected() {
        assertThrows(ApiException.class, () -> service.adjust(adjust(CardCondition.NM, 0, "Charizard", null)));
    }

    @Test void theTablesPlusAndMinusFloorAtZeroToo() {
        CardInventory c = row(1);
        when(repo.lockById(5L)).thenReturn(Optional.of(c));
        assertEquals(0, service.adjustById(5L, -1).quantity());
        assertEquals(0, service.adjustById(5L, -1).quantity());
        assertEquals(1, service.adjustById(5L, 1).quantity());
    }

    @Test void addingByIdToAnExistingCardAddsToItsQuantity() {
        CardInventory c = row(1);
        when(repo.findByTcgPlayerIdAndVariantAndCondition("42360", "auto", CardCondition.NM)).thenReturn(Optional.of(c));
        assertEquals(4, service.create(new InventoryDto.Create("42360", CardCondition.NM, 3, null, null)).quantity());
    }

    @Test void searchTreatsMissingFiltersAsEmpty() {
        when(repo.search("", "", true)).thenReturn(List.of(row(1)));
        assertEquals(1, service.list(null, null, true).size());
        verify(repo).search("", "", true);
    }
}
