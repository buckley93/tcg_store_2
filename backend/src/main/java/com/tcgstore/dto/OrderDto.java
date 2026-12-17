package com.tcgstore.dto;

import com.tcgstore.model.ItemType;
import com.tcgstore.model.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDto {
    private OrderDto() {}

    /** savedPaymentMethodId == null means "pay with a new card". shipmentId/rateId come from /api/shipping/rates. */
    public record CheckoutRequest(@Valid @NotNull AddressDto.Request address, boolean saveAddress,
                                  boolean saveCard, Long savedPaymentMethodId,
                                  @NotBlank String shipmentId, @NotBlank String rateId) {}
    public record CheckoutResponse(Long orderId, String clientSecret, BigDecimal total, boolean usesSavedMethod) {}

    public record QuoteRequest(@Valid @NotNull AddressDto.Request address, @NotBlank String shipmentId, @NotBlank String rateId) {}
    public record QuoteResponse(BigDecimal subtotal, BigDecimal shipping, BigDecimal tax, BigDecimal total) {}

    public record ItemView(ItemType itemType, Long itemId, String description, BigDecimal unitPrice, int quantity) {}
    public record View(Long id, OrderStatus status, BigDecimal subtotal, BigDecimal shipping, BigDecimal tax, BigDecimal total,
                       BigDecimal refundedAmount, String shippingAddress, String shippingCarrier, String shippingService,
                       String trackingNumber, String trackingUrl, String labelUrl,
                       Instant createdAt, Instant paidAt, Instant fulfilledAt,
                       List<ItemView> items, String customerEmail) {}

    /** buyLabel=true buys the postage through EasyPost; otherwise supply the tracking number of a label you bought elsewhere. */
    public record ShipRequest(boolean buyLabel, String carrier, String trackingNumber) {}

    /** amount == null refunds whatever is left. restock only takes effect on a full refund. */
    public record RefundRequest(BigDecimal amount, boolean restock) {}
    public record ReturnRequest(@NotBlank @Size(max = 1000) String reason) {}
}
