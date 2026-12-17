package com.tcgstore.repository;

import com.tcgstore.model.CustomerOrder;
import com.tcgstore.model.OrderStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Long> {
    List<CustomerOrder> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<CustomerOrder> findAllByOrderByCreatedAtDesc();
    Optional<CustomerOrder> findByStripePaymentIntentId(String id);
    List<CustomerOrder> findByStatusAndCreatedAtBefore(OrderStatus status, Instant before);
    List<CustomerOrder> findByStatusInAndCreatedAtBefore(Collection<OrderStatus> statuses, Instant before);
}
