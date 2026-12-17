package com.tcgstore.model;

import com.tcgstore.crypto.AesGcmConverter;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "orders") @Getter @Setter @NoArgsConstructor
public class CustomerOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private OrderStatus status;
    @Column(nullable = false) private BigDecimal subtotal;
    @Column(nullable = false) private BigDecimal shipping;
    @Column(nullable = false) private BigDecimal tax = BigDecimal.ZERO;
    private String taxTransactionId;                            // set once paid; needed to reverse tax on a full refund
    @Column(nullable = false) private BigDecimal refundedAmount = BigDecimal.ZERO;
    private Instant refundedAt;
    private String taxCalculationId;                            // Stripe Tax calculation, turned into a tax transaction on payment
    @Column(nullable = false) private BigDecimal total;
    private String shippingCarrier;
    private String shippingService;
    private String shipmentId;                                  // EasyPost shipment + chosen rate, used to buy the label later
    private String rateId;
    private String trackingNumber;
    private String trackingUrl;
    private String labelUrl;
    @Convert(converter = AesGcmConverter.class) @Column(nullable = false, columnDefinition = "text")
    private String shippingAddress;
    @Column(unique = true) private String stripePaymentIntentId;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    private Instant paidAt;
    private Instant fulfilledAt;
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();
}
