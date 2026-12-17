package com.tcgstore.repository;

import com.tcgstore.model.MerchItem;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MerchItemRepository extends JpaRepository<MerchItem, Long> {
    List<MerchItem> findByQuantityGreaterThanOrderByNameAsc(int qty);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MerchItem m where m.id = :id")
    Optional<MerchItem> lockById(@Param("id") Long id);
}
