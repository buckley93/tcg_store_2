package com.tcgstore.service;

import com.tcgstore.dto.AddressDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.Address;
import com.tcgstore.repository.AddressRepository;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddressService {
    private final AddressRepository repo;
    public AddressService(AddressRepository repo) { this.repo = repo; }

    public Optional<AddressDto.Response> find(Long userId) { return repo.findByUserId(userId).map(AddressService::toResponse); }

    @Transactional
    public AddressDto.Response save(Long userId, AddressDto.Request r) {
        Address a = repo.findByUserId(userId).orElseGet(Address::new);
        a.setUserId(userId);
        apply(a, r);
        return toResponse(repo.save(a));
    }

    /** The address to ship to: the one supplied (optionally saved for next time), or the saved one. */
    @Transactional
    public Address resolve(Long userId, AddressDto.Request supplied, boolean save) {
        if (supplied != null) {
            if (save) save(userId, supplied);
            return toEntity(supplied);
        }
        return repo.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Add a shipping address to continue"));
    }

    public static Address toEntity(AddressDto.Request r) {
        Address a = new Address();
        apply(a, r);
        a.setCountry(r.country().toUpperCase());
        a.setState(r.state().toUpperCase());
        return a;
    }

    private static void apply(Address a, AddressDto.Request r) {
        a.setFullName(r.fullName()); a.setLine1(r.line1()); a.setLine2(r.line2()); a.setCity(r.city());
        a.setState(r.state()); a.setPostalCode(r.postalCode()); a.setCountry(r.country());
    }

    private static AddressDto.Response toResponse(Address a) {
        return new AddressDto.Response(a.getFullName(), a.getLine1(), a.getLine2(), a.getCity(), a.getState(), a.getPostalCode(), a.getCountry());
    }
}
