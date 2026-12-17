package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tcgstore.dto.CatalogDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.CatalogCard;
import com.tcgstore.model.CatalogSet;
import com.tcgstore.model.CatalogSetStatus;
import com.tcgstore.repository.CatalogCardRepository;
import com.tcgstore.repository.CatalogSetRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

class CardCatalogServiceTest {
    private PriceTrackerService prices;
    private InventoryService inventory;
    private CatalogCardRepository cards;
    private CatalogSetRepository sets;
    private CatalogStore store;
    private CardCatalogService catalog;

    @BeforeEach void setUp() {
        prices = mock(PriceTrackerService.class);
        inventory = mock(InventoryService.class);
        cards = mock(CatalogCardRepository.class);
        sets = mock(CatalogSetRepository.class);
        store = mock(CatalogStore.class);
        catalog = new CardCatalogService(prices, inventory, mock(PriceChartingService.class), cards, sets, store);
        when(inventory.stockFor(any())).thenReturn(Map.of());
    }

    private CatalogCard card(String id, String set) {
        CatalogCard c = new CatalogCard();
        c.setTcgPlayerId(id); c.setName("Charizard"); c.setSetName(set); c.setCardNumber("4"); c.setRarity("Holo Rare");
        return c;
    }

    private CatalogDto.Printing printing(String id, String set) {
        return new CatalogDto.Printing(id, "Charizard", set, "4", "Holo Rare", "img", new BigDecimal("300"));
    }

    @SuppressWarnings("unchecked")
    private void localResults(List<CatalogCard> found, long total) {
        when(cards.count()).thenReturn(100L);
        when(cards.findAll(any(Specification.class), any(Pageable.class))).thenAnswer(i -> new PageImpl<>(found, i.getArgument(1), total));
    }

    @Test void withALocalCatalogSearchesAreAnsweredLocallyAtNoCost() {
        localResults(List.of(card("1", "Base Set"), card("2", "Celebrations")), 2);
        when(inventory.stockFor(List.of("1", "2"))).thenReturn(Map.of("1", Map.of("NM", new CatalogDto.StockCell(7L, 2))));
        CatalogDto.PageView v = catalog.search("charizard", "", 0);
        assertEquals(2, v.items().size());
        assertEquals(2, v.items().get(0).stock().get("NM").quantity());
        assertTrue(v.items().get(1).stock().isEmpty());
        verifyNoInteractions(prices);
    }

    @Test void anEmptyLocalCatalogFallsBackToTheProviderAndRemembersTheAnswer() {
        when(cards.count()).thenReturn(0L);
        when(prices.search("charizard", "", 0, 20)).thenReturn(new CatalogDto.Page(List.of(printing("1", "Base Set")), 1, false));
        assertEquals(1, catalog.search("charizard", "", 0).items().size());
        verify(store).remember(any());
    }

    @Test void nothingLocalPlusUnfinishedSetsTriesTheProviderLive() {
        localResults(List.of(), 0);
        when(sets.countByStatus(CatalogSetStatus.PENDING)).thenReturn(2L);
        when(prices.search("newcard", "", 0, 20)).thenReturn(new CatalogDto.Page(List.of(printing("9", "New Set")), 1, false));
        assertEquals("New Set", catalog.search("newcard", "", 0).items().get(0).setName());
    }

    @Test void nothingLocalAndNothingPendingMeansNoMatchWithoutSpendingCredits() {
        localResults(List.of(), 0);
        assertTrue(catalog.search("zzzz", "", 0).items().isEmpty());
        verifyNoInteractions(prices);
    }

    @Test void aSearchNeedsANameOrASet() {
        assertThrows(ApiException.class, () -> catalog.search("", "", 0));
        assertThrows(ApiException.class, () -> catalog.search("c", "", 0));
        verifyNoInteractions(prices, cards);
    }

    @Test void theSetDropdownUsesDownloadedSetsWhenThereAreSome() {
        CatalogSet s = new CatalogSet(); s.setName("Base Set");
        when(sets.findByStatusOrderByNameAsc(CatalogSetStatus.COMPLETE)).thenReturn(List.of(s));
        assertEquals(List.of("Base Set"), catalog.sets());
        verifyNoInteractions(prices);
    }

    @Test void beforeAnythingIsDownloadedTheSetDropdownComesFromTheProvider() {
        when(sets.findByStatusOrderByNameAsc(CatalogSetStatus.COMPLETE)).thenReturn(List.of());
        when(prices.sets()).thenReturn(List.of("Jungle"));
        assertEquals(List.of("Jungle"), catalog.sets());
    }

    @Test void multiWordSearchesSplitIntoWords() {
        assertEquals(List.of("charizard", "base", "set"), CardCatalogService.tokens("  Charizard  Base SET "));
    }
}
