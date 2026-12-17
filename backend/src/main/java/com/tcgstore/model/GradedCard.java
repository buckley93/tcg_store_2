package com.tcgstore.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A unique slab: one cert number = one row. */
@Entity @Table(name = "graded_cards") @Getter @Setter @NoArgsConstructor
public class GradedCard {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private String name;
    private String setName;
    private String cardNumber;
    private String imageUrl;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private GradingCompany company;
    @Column(nullable = false) private String certNumber;
    @Column(nullable = false) private BigDecimal grade;         // 10, 9.5, 9, 8 ...
    @Column(nullable = false) private boolean blackLabel;       // only valid for BGS 10
    @Column(nullable = false) private BigDecimal price;
    @Column(nullable = false) private boolean sold;
    private String priceChartingId;                             // PriceCharting product this slab's value is looked up from
    @Column(nullable = false) private boolean autoPrice;        // true = the daily job keeps the price in step with PriceCharting
    private Instant priceUpdatedAt;
}
