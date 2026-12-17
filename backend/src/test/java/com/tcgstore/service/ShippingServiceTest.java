package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tcgstore.TestProps;
import com.tcgstore.model.ItemType;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ShippingServiceTest {
    private final ShippingService shipping = new ShippingService(TestProps.props());

    @Test void weightIsPackagingPlusEachItemType() {
        Map<ItemType, Integer> qty = new EnumMap<>(ItemType.class);
        qty.put(ItemType.CARD, 3);     // 3 x 0.5
        qty.put(ItemType.GRADED, 1);   // 1 x 4.0
        qty.put(ItemType.MERCH, 1);    // 1 x 8.0
        assertEquals(15.5, shipping.weightOz(qty), 0.001);   // + 2.0 packaging
    }

    @Test void emptyCartWeighsJustThePackaging() {
        assertEquals(2.0, shipping.weightOz(new EnumMap<>(ItemType.class)), 0.001);
    }
}
