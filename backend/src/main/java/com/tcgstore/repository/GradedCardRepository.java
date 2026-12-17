package com.tcgstore.repository;

import com.tcgstore.model.GradedCard;
import com.tcgstore.model.GradingCompany;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GradedCardRepository extends JpaRepository<GradedCard, Long> {
    @Query("select g from GradedCard g where g.sold = false "
         + "and (lower(g.name) like lower(concat('%', :q, '%')) or lower(g.setName) like lower(concat('%', :q, '%'))) "
         + "and (:set = '' or g.setName = :set) order by g.name, g.setName")
    List<GradedCard> searchAvailable(@Param("q") String q, @Param("set") String set);

    @Query("select g.setName, count(g) from GradedCard g where g.sold = false and g.setName is not null group by g.setName order by g.setName")
    List<Object[]> countAvailableBySet();

    List<GradedCard> findByAutoPriceTrueAndSoldFalse();
    boolean existsByCompanyAndCertNumber(GradingCompany company, String certNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GradedCard g where g.id = :id")
    Optional<GradedCard> lockById(@Param("id") Long id);
}
