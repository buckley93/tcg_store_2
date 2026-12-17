package com.tcgstore.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Snapshot of what was bought, so later price/name changes don't rewrite history. */
@Entity @Table(name = "order_items") @Getter @Setter @NoArgsConstructor
public class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "order_id") private CustomerOrder order;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private ItemType itemType;
    @Column(nullable = false) private Long itemId;
    @Column(nullable = false) private String description;
    @Column(nullable = false) private BigDecimal unitPrice;
    @Column(nullable = false) private int quantity;
}
