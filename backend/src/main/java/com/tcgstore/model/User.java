package com.tcgstore.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "users") @Getter @Setter @NoArgsConstructor
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true) private String email;
    @Column(name = "password_hash", nullable = false) private String passwordHash; // BCrypt hash
    private String firstName;
    private String lastName;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Role role = Role.CUSTOMER;
    private String stripeCustomerId;
    @Column(nullable = false) private boolean emailVerified;
    @Column(nullable = false) private int failedLoginAttempts;
    private Instant lockedUntil;
    @Column(nullable = false) private Instant createdAt = Instant.now();
}
