package com.tcgstore.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "merch_items") @Getter @Setter @NoArgsConstructor
public class MerchItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private String name;
    @Column(columnDefinition = "text") private String description;
    private String imageUrl;
    @Column(nullable = false) private String category = "OTHER";
    @Column(nullable = false) private BigDecimal price;
    @Column(nullable = false) private int quantity;
}
