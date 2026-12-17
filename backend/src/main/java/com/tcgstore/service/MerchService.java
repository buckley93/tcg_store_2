package com.tcgstore.service;

import com.tcgstore.dto.MerchDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.MerchItem;
import com.tcgstore.repository.MerchItemRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Other" products: plushies, sleeves, binders, etc. */
@Service
public class MerchService {
    private final MerchItemRepository repo;
    public MerchService(MerchItemRepository repo) { this.repo = repo; }

    public List<MerchDto.View> listAvailable() { return repo.findByQuantityGreaterThanOrderByNameAsc(0).stream().map(MerchService::toView).toList(); }
    public List<MerchDto.View> listAll() { return repo.findAll().stream().map(MerchService::toView).toList(); }

    @Transactional public MerchDto.View create(MerchDto.Request r) { return toView(repo.save(apply(new MerchItem(), r))); }

    @Transactional
    public MerchDto.View update(Long id, MerchDto.Request r) {
        return toView(apply(repo.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Item not found")), r));
    }

    @Transactional public void delete(Long id) { repo.deleteById(id); }

    private MerchItem apply(MerchItem m, MerchDto.Request r) {
        m.setName(r.name()); m.setDescription(r.description()); m.setImageUrl(r.imageUrl());
        m.setCategory(r.category() == null || r.category().isBlank() ? "OTHER" : r.category());
        m.setPrice(r.price()); m.setQuantity(r.quantity());
        return m;
    }

    static MerchDto.View toView(MerchItem m) {
        return new MerchDto.View(m.getId(), m.getName(), m.getDescription(), m.getImageUrl(), m.getCategory(), m.getPrice(), m.getQuantity());
    }
}
