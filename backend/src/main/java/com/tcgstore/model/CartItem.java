package com.tcgstore.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "cart_items") @Getter @Setter @NoArgsConstructor
public class CartItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "cart_id") private Cart cart;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private ItemType itemType;
    @Column(nullable = false) private Long itemId;
    @Column(nullable = false) private int quantity;
}
