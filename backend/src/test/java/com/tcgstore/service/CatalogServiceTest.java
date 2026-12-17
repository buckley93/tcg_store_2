package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.tcgstore.exception.ApiException;
import com.tcgstore.model.*;
import com.tcgstore.repository.CardInventoryRepository;
import com.tcgstore.repository.GradedCardRepository;
import com.tcgstore.repository.MerchItemRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CatalogServiceTest {
    private CardInventoryRepository cards;
    private GradedCardRepository graded;
    private MerchItemRepository merch;
    private CatalogService catalog;

    @BeforeEach void setUp() {
        cards = mock(CardInventoryRepository.class);
        graded = mock(GradedCardRepository.class);
        merch = mock(MerchItemRepository.class);
        catalog = new CatalogService(cards, graded, merch);
    }

    private CardInventory card(int qty) {
        CardInventory c = new CardInventory();
        c.setName("Pikachu"); c.setCondition(CardCondition.LP); c.setPrice(new BigDecimal("3.00")); c.setQuantity(qty);
        return c;
    }

    @Test void takingStockDecrementsIt() {
        CardInventory c = card(5);
        when(cards.lockById(1L)).thenReturn(Optional.of(c));
        catalog.take(ItemType.CARD, 1L, 2);
        assertEquals(3, c.getQuantity());
    }

    @Test void takingMoreThanInStockFailsAndLeavesStockAlone() {
        CardInventory c = card(1);
        when(cards.lockById(1L)).thenReturn(Optional.of(c));
        ApiException e = assertThrows(ApiException.class, () -> catalog.take(ItemType.CARD, 1L, 2));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals(1, c.getQuantity());
    }

    @Test void aSlabCanOnlyBeSoldOnce() {
        GradedCard g = new GradedCard();
        g.setName("Mew"); g.setCompany(GradingCompany.PSA); g.setCertNumber("1"); g.setGrade(BigDecimal.TEN); g.setPrice(BigDecimal.TEN);
        when(graded.lockById(2L)).thenReturn(Optional.of(g));
        catalog.take(ItemType.GRADED, 2L, 1);
        assertTrue(g.isSold());
        assertThrows(ApiException.class, () -> catalog.take(ItemType.GRADED, 2L, 1));
    }

    @Test void restockPutsStockAndSlabsBack() {
        CardInventory c = card(0);
        GradedCard g = new GradedCard(); g.setSold(true);
        MerchItem m = new MerchItem(); m.setQuantity(1);
        when(cards.lockById(1L)).thenReturn(Optional.of(c));
        when(graded.lockById(2L)).thenReturn(Optional.of(g));
        when(merch.lockById(3L)).thenReturn(Optional.of(m));
        catalog.restock(ItemType.CARD, 1L, 2);
        catalog.restock(ItemType.GRADED, 2L, 1);
        catalog.restock(ItemType.MERCH, 3L, 4);
        assertEquals(2, c.getQuantity());
        assertFalse(g.isSold());
        assertEquals(5, m.getQuantity());
    }

    @Test void descriptionsIncludeConditionAndSlabDetails() {
        CardInventory c = card(1); c.setSetName("Base Set"); c.setCardNumber("58");
        when(cards.findById(1L)).thenReturn(Optional.of(c));
        assertEquals("Pikachu (Base Set #58) - LP", catalog.resolve(ItemType.CARD, 1L).description());

        GradedCard g = new GradedCard();
        g.setName("Charizard"); g.setCompany(GradingCompany.BGS); g.setCertNumber("999"); g.setGrade(new BigDecimal("10.0")); g.setBlackLabel(true); g.setPrice(BigDecimal.TEN);
        when(graded.findById(2L)).thenReturn(Optional.of(g));
        assertEquals("BGS 10 Black Label Charizard (cert 999)", catalog.resolve(ItemType.GRADED, 2L).description());
    }
}
