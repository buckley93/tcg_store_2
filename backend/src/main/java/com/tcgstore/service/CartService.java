package com.tcgstore.service;

import com.tcgstore.config.AppProperties;
import com.tcgstore.dto.CartDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.Cart;
import com.tcgstore.model.CartItem;
import com.tcgstore.model.ItemType;
import com.tcgstore.repository.CartRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Carts live in the database, so they follow the user across devices ("saved for later"). */
@Service
public class CartService {
    private final CartRepository carts;
    private final CatalogService catalog;
    private final AppProperties props;

    public CartService(CartRepository carts, CatalogService catalog, AppProperties props) {
        this.carts = carts; this.catalog = catalog; this.props = props;
    }

    @Transactional
    public Cart getOrCreate(Long userId) {
        return carts.findByUserId(userId).orElseGet(() -> { Cart c = new Cart(); c.setUserId(userId); return carts.save(c); });
    }

    @Transactional
    public CartDto.View view(Long userId) { return toView(getOrCreate(userId)); }

    @Transactional
    public CartDto.View add(Long userId, CartDto.AddRequest r) {
        Cart cart = getOrCreate(userId);
        CatalogService.Resolved item = catalog.resolve(r.itemType(), r.itemId());
        int qty = r.itemType() == ItemType.GRADED ? 1 : r.quantity();
        CartItem existing = cart.getItems().stream()
                .filter(i -> i.getItemType() == r.itemType() && i.getItemId().equals(r.itemId())).findFirst().orElse(null);
        int wanted = r.itemType() == ItemType.GRADED ? 1 : qty + (existing == null ? 0 : existing.getQuantity());
        if (wanted > item.stock()) throw new ApiException(HttpStatus.CONFLICT, "Only " + item.stock() + " available");
        if (existing != null) existing.setQuantity(wanted);
        else {
            CartItem ci = new CartItem();
            ci.setCart(cart); ci.setItemType(r.itemType()); ci.setItemId(r.itemId()); ci.setQuantity(qty);
            cart.getItems().add(ci);
        }
        cart.setUpdatedAt(Instant.now());
        return toView(cart);
    }

    @Transactional
    public CartDto.View setQuantity(Long userId, Long cartItemId, int quantity) {
        Cart cart = getOrCreate(userId);
        CartItem ci = cart.getItems().stream().filter(i -> i.getId().equals(cartItemId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cart item not found"));
        if (quantity == 0) cart.getItems().remove(ci);
        else {
            int stock = catalog.resolve(ci.getItemType(), ci.getItemId()).stock();
            if (quantity > stock) throw new ApiException(HttpStatus.CONFLICT, "Only " + stock + " available");
            ci.setQuantity(ci.getItemType() == ItemType.GRADED ? 1 : quantity);
        }
        cart.setUpdatedAt(Instant.now());
        return toView(cart);
    }

    @Transactional
    public void clear(Long userId) { getOrCreate(userId).getItems().clear(); }

    private CartDto.View toView(Cart cart) {
        List<CartDto.Line> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        var it = cart.getItems().iterator();
        while (it.hasNext()) {
            CartItem ci = it.next();
            CatalogService.Resolved r;
            try { r = catalog.resolve(ci.getItemType(), ci.getItemId()); }
            catch (ApiException e) { it.remove(); continue; }   // product was deleted
            BigDecimal lineTotal = r.price().multiply(BigDecimal.valueOf(ci.getQuantity()));
            subtotal = subtotal.add(lineTotal);
            lines.add(new CartDto.Line(ci.getId(), ci.getItemType(), ci.getItemId(), r.description(), r.imageUrl(),
                    r.price(), ci.getQuantity(), lineTotal, r.stock()));
        }
        // shipping and tax depend on the destination, so they are calculated at checkout
        return new CartDto.View(lines, subtotal, BigDecimal.ZERO, subtotal);
    }
}
