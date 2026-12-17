package com.tcgstore.repository;

import com.tcgstore.model.SavedPaymentMethod;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SavedPaymentMethodRepository extends JpaRepository<SavedPaymentMethod, Long> {
    List<SavedPaymentMethod> findByUserId(Long userId);
    Optional<SavedPaymentMethod> findByIdAndUserId(Long id, Long userId);
    Optional<SavedPaymentMethod> findByStripePaymentMethodId(String id);
}
