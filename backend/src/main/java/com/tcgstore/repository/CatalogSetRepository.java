package com.tcgstore.repository;

import com.tcgstore.model.CatalogSet;
import com.tcgstore.model.CatalogSetStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogSetRepository extends JpaRepository<CatalogSet, Long> {
    Optional<CatalogSet> findByProviderId(String providerId);
    /** Newest sets first, so a fresh release is downloaded before old ones. */
    List<CatalogSet> findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus status);
    List<CatalogSet> findAllByOrderByReleaseDateDescNameAsc();
    List<CatalogSet> findByStatusOrderByNameAsc(CatalogSetStatus status);
    long countByStatus(CatalogSetStatus status);
}
