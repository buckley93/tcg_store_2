package com.tcgstore.repository;

import com.tcgstore.model.AuthToken;
import com.tcgstore.model.AuthTokenType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {
    Optional<AuthToken> findByTokenHashAndType(String tokenHash, AuthTokenType type);
}
