package com.tcgstore.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One printing of a card, kept locally so searching is instant and costs no API credits. Prices are not stored here. */
@Entity @Table(name = "catalog_cards") @Getter @Setter @NoArgsConstructor
public class CatalogCard {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true) private String tcgPlayerId;
    @Column(nullable = false) private String name;
    private String setName;
    private String setProviderId;
    private LocalDate setReleaseDate;
    private String cardNumber;
    private String rarity;
    private String imageUrl;
}
