package com.tcgstore.service;

import com.tcgstore.dto.CatalogDto;
import com.tcgstore.model.CatalogCard;
import com.tcgstore.model.CatalogSet;
import com.tcgstore.model.CatalogSetStatus;
import com.tcgstore.repository.CatalogCardRepository;
import com.tcgstore.repository.CatalogSetRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Database writes for the local catalog, kept in their own bean so each set is saved in one transaction. */
@Service
public class CatalogStore {
    private final CatalogCardRepository cards;
    private final CatalogSetRepository sets;

    public CatalogStore(CatalogCardRepository cards, CatalogSetRepository sets) { this.cards = cards; this.sets = sets; }

    /** Saves a downloaded set (adding new cards, updating existing ones) and marks the set COMPLETE. */
    @Transactional
    public void saveSet(CatalogSet set, List<CatalogDto.Printing> printings) {
        int saved = upsert(printings, set.getProviderId(), set.getName(), set.getReleaseDate());
        set.setStatus(CatalogSetStatus.COMPLETE);
        set.setCardsDownloaded(saved);
        set.setSyncedAt(Instant.now());
        set.setNote(null);
        sets.save(set);
    }

    /** Cards found by a live search that aren't in the local copy yet (so the next search is free). */
    @Transactional
    public void remember(List<CatalogDto.Printing> printings) { upsert(printings, null, null, null); }

    @Transactional
    public void markFailed(CatalogSet set, String note) {
        set.setStatus(CatalogSetStatus.FAILED);
        set.setNote(note == null ? null : note.substring(0, Math.min(note.length(), 290)));
        sets.save(set);
    }

    private int upsert(List<CatalogDto.Printing> printings, String setProviderId, String setName, java.time.LocalDate released) {
        Collection<String> ids = printings.stream().map(CatalogDto.Printing::tcgPlayerId).toList();
        Map<String, CatalogCard> existing = cards.findByTcgPlayerIdIn(ids).stream()
                .collect(Collectors.toMap(CatalogCard::getTcgPlayerId, c -> c, (a, b) -> a, HashMap::new));
        int saved = 0;
        for (CatalogDto.Printing p : printings) {
            if (p.name() == null || p.name().isBlank()) continue;
            CatalogCard c = existing.computeIfAbsent(p.tcgPlayerId(), k -> { CatalogCard n = new CatalogCard(); n.setTcgPlayerId(k); return n; });
            c.setName(p.name());
            c.setSetName(setName != null ? setName : (p.setName() != null ? p.setName() : c.getSetName()));
            if (setProviderId != null) c.setSetProviderId(setProviderId);
            if (released != null) c.setSetReleaseDate(released);
            c.setCardNumber(p.cardNumber()); c.setRarity(p.rarity()); c.setImageUrl(p.imageUrl());
            saved++;
        }
        cards.saveAll(existing.values());
        return saved;
    }
}
