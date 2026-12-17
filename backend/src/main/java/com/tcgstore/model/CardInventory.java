package com.tcgstore.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One row per card + printing variant + condition. */
@Entity @Table(name = "card_inventory") @Getter @Setter @NoArgsConstructor
public class CardInventory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private String tcgPlayerId;       // TCGplayer product id (the number in the product URL)
    @Column(nullable = false) private String name;
    private String setName;
    private String cardNumber;
    private String imageUrl;
    @Column(nullable = false) private String variant = "auto";  // holofoil, normal, reverseHolofoil, ... or auto
    @Enumerated(EnumType.STRING) @Column(nullable = false) private CardCondition condition;
    @Column(nullable = false) private BigDecimal price;
    @Column(nullable = false) private int quantity;
    @Column(nullable = false) private boolean priceLocked;      // admin override: daily job skips it
    private Instant priceUpdatedAt;
}
