package com.tcgstore.repository;

import com.tcgstore.model.CatalogCard;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CatalogCardRepository extends JpaRepository<CatalogCard, Long>, JpaSpecificationExecutor<CatalogCard> {
    List<CatalogCard> findByTcgPlayerIdIn(Collection<String> ids);
}
