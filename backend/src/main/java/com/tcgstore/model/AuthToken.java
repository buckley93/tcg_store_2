package com.tcgstore.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One-time emailed token. Only a SHA-256 hash is stored, so a database leak can't be used to take over accounts. */
@Entity @Table(name = "auth_tokens") @Getter @Setter @NoArgsConstructor
public class AuthToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private AuthTokenType type;
    @Column(nullable = false, unique = true) private String tokenHash;
    @Column(nullable = false) private Instant expiresAt;
    private Instant usedAt;
}
