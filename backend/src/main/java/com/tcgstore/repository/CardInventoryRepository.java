package com.tcgstore.repository;

import com.tcgstore.model.CardCondition;
import com.tcgstore.model.CardInventory;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CardInventoryRepository extends JpaRepository<CardInventory, Long> {
    /** q matches the card name OR the set name; set (when not empty) must match the set exactly. */
    @Query("select c from CardInventory c where (:inStock = false or c.quantity > 0) "
         + "and (lower(c.name) like lower(concat('%', :q, '%')) or lower(c.setName) like lower(concat('%', :q, '%'))) "
         + "and (:set = '' or c.setName = :set) order by c.name, c.setName, c.condition")
    List<CardInventory> search(@Param("q") String q, @Param("set") String set, @Param("inStock") boolean inStock);

    /** [set name, number of different cards in stock] for each set. */
    @Query("select c.setName, count(distinct c.tcgPlayerId) from CardInventory c "
         + "where c.quantity > 0 and c.setName is not null group by c.setName order by c.setName")
    List<Object[]> countInStockBySet();

    Optional<CardInventory> findByTcgPlayerIdAndVariantAndCondition(String id, String variant, CardCondition c);
    List<CardInventory> findByTcgPlayerIdInAndVariant(Collection<String> ids, String variant);
    List<CardInventory> findByTcgPlayerIdAndPriceLockedFalse(String id);

    @Query("select distinct c.tcgPlayerId from CardInventory c where c.priceLocked = false")
    List<String> findUnlockedPlayerIds();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CardInventory c where c.id = :id")
    Optional<CardInventory> lockById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CardInventory c where c.tcgPlayerId = :id and c.variant = :variant and c.condition = :condition")
    Optional<CardInventory> lockByKey(@Param("id") String id, @Param("variant") String variant, @Param("condition") CardCondition condition);
}
