package com.tcgstore.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A card set the price provider knows about, and whether its cards have been downloaded into catalog_cards. */
@Entity @Table(name = "catalog_sets") @Getter @Setter @NoArgsConstructor
public class CatalogSet {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true) private String providerId;
    @Column(nullable = false) private String name;
    private Integer cardCount;                                   // cards the provider says the set has
    private LocalDate releaseDate;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private CatalogSetStatus status = CatalogSetStatus.PENDING;
    @Column(nullable = false) private int cardsDownloaded;
    private Instant syncedAt;
    @Column(nullable = false) private Instant firstSeenAt = Instant.now();
    private String note;
}
