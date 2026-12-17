package com.tcgstore.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Only a Stripe token + display info. Raw card numbers never touch this server. */
@Entity @Table(name = "saved_payment_methods") @Getter @Setter @NoArgsConstructor
public class SavedPaymentMethod {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(nullable = false, unique = true) private String stripePaymentMethodId;
    private String brand;
    private String last4;
    private Integer expMonth;
    private Integer expYear;
}
