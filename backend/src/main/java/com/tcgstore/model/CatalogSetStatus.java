package com.tcgstore.model;

public enum CatalogSetStatus {
    PENDING,    // known, cards not downloaded yet (or the set grew and needs re-downloading)
    COMPLETE,   // every card downloaded
    SKIPPED,    // you chose not to download it (e.g. a language or product line you don't sell)
    FAILED      // the last download attempt failed; see the note
}
