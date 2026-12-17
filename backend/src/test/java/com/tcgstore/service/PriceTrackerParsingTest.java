package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tcgstore.dto.CatalogDto;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PriceTrackerParsingTest {
    private JsonNode json(String s) throws Exception { return new ObjectMapper().readTree(s); }

    @Test void readsCardsAndFallsBackToTheTcgplayerImage() throws Exception {
        List<CatalogDto.Printing> out = PriceTrackerService.parsePrintings(json("""
            [{"tcgPlayerId":"42360","name":"Charizard","setName":"Base Set","cardNumber":"4","rarity":"Holo Rare","prices":{"market":300.5}},
             {"tcgPlayerId":43001,"name":"Blastoise","set":{"name":"Base Set"},"number":"2","imageCdnUrl":"https://cdn/x.png"}]
            """));
        assertEquals(2, out.size());
        assertEquals("Charizard", out.get(0).name());
        assertEquals("https://product-images.tcgplayer.com/fit-in/437x610/42360.jpg", out.get(0).imageUrl());
        assertEquals(0, new java.math.BigDecimal("300.5").compareTo(out.get(0).marketPrice()));
        assertEquals("43001", out.get(1).tcgPlayerId());          // numeric ids are accepted
        assertEquals("Base Set", out.get(1).setName());           // nested set name
        assertEquals("2", out.get(1).cardNumber());               // alternative field name
        assertEquals("https://cdn/x.png", out.get(1).imageUrl());
    }

    @Test void cardsWithoutAnIdAreSkipped() throws Exception {
        assertTrue(PriceTrackerService.parsePrintings(json("[{\"name\":\"No id\"}]")).isEmpty());
        assertTrue(PriceTrackerService.parsePrintings(json("{}")).isEmpty());
    }

    @Test void readsSetsWithCountsDatesAndLanguage() throws Exception {
        List<PriceTrackerService.SetInfo> sets = PriceTrackerService.parseSets(json("""
            {"data":[{"id":"abc","tcgPlayerId":1407,"name":"Base Set","cardCount":102,"releaseDate":"1999-01-09T00:00:00.000Z","language":"english"},
                     {"id":"only-id","name":"Jungle","totalCards":64},
                     {"name":"No id at all"}]}
            """));
        assertEquals(2, sets.size());
        assertEquals("1407", sets.get(0).providerId());           // prefers the TCGplayer group id
        assertEquals(102, sets.get(0).cardCount());
        assertEquals(LocalDate.of(1999, 1, 9), sets.get(0).releaseDate());
        assertEquals("english", sets.get(0).language());
        assertEquals("only-id", sets.get(1).providerId());
        assertEquals(64, sets.get(1).cardCount());
        assertNull(sets.get(1).releaseDate());
    }
}
