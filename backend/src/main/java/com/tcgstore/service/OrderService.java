package com.tcgstore.service;

import com.stripe.model.PaymentIntent;
import com.tcgstore.config.AppProperties;
import com.tcgstore.dto.CartDto;
import com.tcgstore.dto.OrderDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.*;
import com.tcgstore.repository.CustomerOrderRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private final CustomerOrderRepository orders;
    private final CartService carts;
    private final CatalogService catalog;
    private final AddressService addresses;
    private final PaymentService payments;
    private final ShippingService shipping;
    private final TaxService taxes;
    private final EmailService email;
    private final UserService users;
    private final AppProperties props;
    private final Counter paidOrders;

    public OrderService(CustomerOrderRepository orders, CartService carts, CatalogService catalog, AddressService addresses,
                        PaymentService payments, ShippingService shipping, TaxService taxes, EmailService email,
                        UserService users, AppProperties props, MeterRegistry metrics) {
        this.orders = orders; this.carts = carts; this.catalog = catalog; this.addresses = addresses; this.payments = payments;
        this.shipping = shipping; this.taxes = taxes; this.email = email; this.users = users; this.props = props;
        this.paidOrders = Counter.builder("tcg.orders.paid").description("Orders whose payment succeeded").register(metrics);
    }

    /** Price preview for the checkout page: subtotal + the chosen shipping rate + sales tax. Takes no stock. */
    @Transactional
    public OrderDto.QuoteResponse quote(Long userId, OrderDto.QuoteRequest r) {
        requireVerified(users.require(userId));
        CartDto.View v = carts.view(userId);
        if (v.lines().isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Your cart is empty");
        Map<ItemType, Integer> qty = new EnumMap<>(ItemType.class);
        v.lines().forEach(l -> qty.merge(l.itemType(), l.quantity(), Integer::sum));
        BigDecimal ship = shipping.withHandling(shipping.verifiedRate(r.shipmentId(), r.rateId(), r.address(), qty).carrierAmount());
        List<TaxService.Line> lines = v.lines().stream().map(l -> new TaxService.Line("cart-" + l.id(), l.lineTotal())).toList();
        TaxService.Result tax = taxes.calculate(lines, ship, AddressService.toEntity(r.address()));
        return new OrderDto.QuoteResponse(v.subtotal(), ship, tax.taxAmount(), v.subtotal().add(ship).add(tax.taxAmount()));
    }

    /** Reserves stock, prices shipping and tax, snapshots the cart into an order, and opens a Stripe PaymentIntent. */
    @Transactional
    public OrderDto.CheckoutResponse checkout(Long userId, OrderDto.CheckoutRequest r) {
        User user = users.require(userId);
        requireVerified(user);
        Cart cart = carts.getOrCreate(userId);
        if (cart.getItems().isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Your cart is empty");
        Address to = addresses.resolve(userId, r.address(), r.saveAddress());

        CustomerOrder o = new CustomerOrder();
        o.setUserId(userId);
        o.setStatus(OrderStatus.PENDING_PAYMENT);
        o.setShippingAddress(to.asText());
        BigDecimal subtotal = BigDecimal.ZERO;
        Map<ItemType, Integer> qty = new EnumMap<>(ItemType.class);
        List<TaxService.Line> taxLines = new ArrayList<>();
        int n = 0;
        for (CartItem ci : cart.getItems()) {
            int q = ci.getItemType() == ItemType.GRADED ? 1 : ci.getQuantity();
            CatalogService.Resolved item = catalog.take(ci.getItemType(), ci.getItemId(), q);   // throws if out of stock
            OrderItem oi = new OrderItem();
            oi.setOrder(o); oi.setItemType(ci.getItemType()); oi.setItemId(ci.getItemId());
            oi.setDescription(item.description()); oi.setUnitPrice(item.price()); oi.setQuantity(q);
            o.getItems().add(oi);
            BigDecimal line = item.price().multiply(BigDecimal.valueOf(q));
            subtotal = subtotal.add(line);
            qty.merge(ci.getItemType(), q, Integer::sum);
            taxLines.add(new TaxService.Line("item-" + (++n), line));
        }

        ShippingService.Rate rate = shipping.verifiedRate(r.shipmentId(), r.rateId(), r.address(), qty);
        BigDecimal ship = shipping.withHandling(rate.carrierAmount());
        TaxService.Result tax = taxes.calculate(taxLines, ship, to);

        o.setSubtotal(subtotal);
        o.setShipping(ship);
        o.setTax(tax.taxAmount());
        o.setTaxCalculationId(tax.calculationId());
        o.setTotal(subtotal.add(ship).add(tax.taxAmount()));
        o.setShippingCarrier(rate.carrier()); o.setShippingService(rate.service());
        o.setShipmentId(rate.shipmentId()); o.setRateId(rate.rateId());
        o = orders.save(o);

        PaymentIntent pi = payments.createIntent(user, o, r.saveCard(), r.savedPaymentMethodId());
        o.setStripePaymentIntentId(pi.getId());
        cart.getItems().clear();
        return new OrderDto.CheckoutResponse(o.getId(), pi.getClientSecret(), o.getTotal(), r.savedPaymentMethodId() != null);
    }

    /** Stripe webhook: payment_intent.succeeded. Idempotent. Emails the customer and the owner. */
    @Transactional
    public void markPaid(String paymentIntentId) {
        orders.findByStripePaymentIntentId(paymentIntentId).ifPresent(o -> {
            if (o.getStatus() != OrderStatus.PENDING_PAYMENT) return;
            o.setStatus(OrderStatus.PROCESSING);
            o.setPaidAt(Instant.now());
            o.setTaxTransactionId(taxes.record(o.getTaxCalculationId(), o.getId()));
            paidOrders.increment();
            String customerEmail = users.require(o.getUserId()).getEmail();
            email.sendOrderConfirmation(o, customerEmail);
            email.sendOrderPaidToOwner(o, customerEmail);
        });
    }

    /** Stripe webhook: payment_intent.canceled. Returns stock. Idempotent. */
    @Transactional
    public void cancelUnpaid(String paymentIntentId) {
        orders.findByStripePaymentIntentId(paymentIntentId).ifPresent(this::cancel);
    }

    @Transactional
    public void expireUnpaid() {
        Instant cutoff = Instant.now().minus(props.unpaidOrderMinutes(), ChronoUnit.MINUTES);
        for (CustomerOrder o : orders.findByStatusAndCreatedAtBefore(OrderStatus.PENDING_PAYMENT, cutoff)) {
            cancel(o);
            if (o.getStripePaymentIntentId() != null) payments.cancelIntent(o.getStripePaymentIntentId());
        }
    }

    private void cancel(CustomerOrder o) {
        if (o.getStatus() != OrderStatus.PENDING_PAYMENT) return;
        o.setStatus(OrderStatus.CANCELLED);
        o.getItems().forEach(i -> catalog.restock(i.getItemType(), i.getItemId(), i.getQuantity()));
    }

    /** Retention: fulfilled, cancelled and refunded orders older than app.order-retention-years (7) are deleted. */
    @Transactional
    public int purgeExpired() {
        Instant cutoff = ZonedDateTime.now(ZoneOffset.UTC).minusYears(props.orderRetentionYears()).toInstant();
        List<CustomerOrder> old = orders.findByStatusInAndCreatedAtBefore(List.of(OrderStatus.FULFILLED, OrderStatus.CANCELLED, OrderStatus.REFUNDED), cutoff);
        orders.deleteAll(old);
        return old.size();
    }

    @Transactional(readOnly = true)
    public List<OrderDto.View> mine(Long userId) {
        return orders.findByUserIdOrderByCreatedAtDesc(userId).stream().map(o -> toView(o, null, false)).toList();
    }

    @Transactional(readOnly = true)
    public OrderDto.View mine(Long userId, Long id) {
        CustomerOrder o = orders.findById(id).filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
        return toView(o, null, false);
    }

    @Transactional(readOnly = true)
    public List<OrderDto.View> all() {
        return orders.findAllByOrderByCreatedAtDesc().stream().map(o -> toView(o, users.require(o.getUserId()).getEmail(), true)).toList();
    }

    /** Admin: PROCESSING -> FULFILLED. Optionally buys the label, then emails the customer their tracking. */
    @Transactional
    public OrderDto.View ship(Long id, OrderDto.ShipRequest r) {
        CustomerOrder o = orders.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
        if (o.getStatus() != OrderStatus.PROCESSING) throw new ApiException(HttpStatus.CONFLICT, "Only paid orders can be shipped");
        if (r.buyLabel()) {
            if (o.getShipmentId() == null || o.getRateId() == null) throw new ApiException(HttpStatus.CONFLICT, "No shipping rate is stored for this order. Enter a tracking number instead.");
            ShippingService.Label l = shipping.buyLabel(o.getShipmentId(), o.getRateId());
            if (l.carrier() != null) o.setShippingCarrier(l.carrier());
            if (l.service() != null && !l.service().isBlank()) o.setShippingService(l.service());
            o.setTrackingNumber(l.trackingNumber()); o.setTrackingUrl(l.trackingUrl()); o.setLabelUrl(l.labelUrl());
        } else {
            if (r.trackingNumber() == null || r.trackingNumber().isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the tracking number");
            o.setTrackingNumber(r.trackingNumber().trim());
            if (r.carrier() != null && !r.carrier().isBlank()) o.setShippingCarrier(r.carrier().trim());
        }
        o.setStatus(OrderStatus.FULFILLED);
        o.setFulfilledAt(Instant.now());
        String customerEmail = users.require(o.getUserId()).getEmail();
        email.sendShipped(o, customerEmail);
        return toView(o, customerEmail, true);
    }

    /** Admin: refund part or all of a paid order through Stripe. A full refund marks it REFUNDED and reverses its sales tax. */
    @Transactional
    public OrderDto.View refund(Long id, OrderDto.RefundRequest r) {
        CustomerOrder o = orders.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
        if (o.getStatus() != OrderStatus.PROCESSING && o.getStatus() != OrderStatus.FULFILLED)
            throw new ApiException(HttpStatus.CONFLICT, "Only paid orders can be refunded");
        BigDecimal remaining = o.getTotal().subtract(o.getRefundedAmount());
        BigDecimal amount = r.amount() == null ? remaining : r.amount().setScale(2, RoundingMode.HALF_UP);
        if (amount.signum() <= 0 || amount.compareTo(remaining) > 0)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Refund must be between $0.01 and $" + remaining);
        payments.refund(o.getStripePaymentIntentId(), cents(amount), "refund-" + o.getId() + "-" + cents(o.getRefundedAmount()) + "-" + cents(amount));
        applyRefund(o, o.getRefundedAmount().add(amount), r.restock());
        return toView(o, users.require(o.getUserId()).getEmail(), true);
    }

    /** Stripe webhook charge.refunded: picks up refunds issued in the Stripe Dashboard. Idempotent. */
    @Transactional
    public void applyRefundFromWebhook(String paymentIntentId, long amountRefundedCents) {
        if (paymentIntentId == null) return;
        orders.findByStripePaymentIntentId(paymentIntentId).ifPresent(o -> {
            if (o.getStatus() == OrderStatus.PENDING_PAYMENT || o.getStatus() == OrderStatus.CANCELLED) return;
            applyRefund(o, BigDecimal.valueOf(amountRefundedCents, 2), false);
        });
    }

    private void applyRefund(CustomerOrder o, BigDecimal newTotalRefunded, boolean restock) {
        if (newTotalRefunded.compareTo(o.getRefundedAmount()) <= 0) return;   // already recorded
        BigDecimal delta = newTotalRefunded.subtract(o.getRefundedAmount());
        o.setRefundedAmount(newTotalRefunded);
        o.setRefundedAt(Instant.now());
        boolean full = newTotalRefunded.compareTo(o.getTotal()) >= 0;
        if (full) {
            o.setStatus(OrderStatus.REFUNDED);
            taxes.reverseFull(o.getTaxTransactionId(), o.getId());
            if (restock) o.getItems().forEach(i -> catalog.restock(i.getItemType(), i.getItemId(), i.getQuantity()));
        }
        email.sendRefund(o, users.require(o.getUserId()).getEmail(), delta, full);
    }

    /** Customer asks to send something back. Emails you the details; you decide and refund from Admin. */
    @Transactional(readOnly = true)
    public void requestReturn(Long userId, Long orderId, String reason) {
        CustomerOrder o = orders.findById(orderId).filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
        if (o.getStatus() != OrderStatus.FULFILLED) throw new ApiException(HttpStatus.CONFLICT, "Returns can only be requested for shipped orders");
        String customerEmail = users.require(userId).getEmail();
        email.sendReturnRequestToOwner(o, customerEmail, reason);
        email.sendReturnAcknowledgement(customerEmail, o.getId());
    }

    private void requireVerified(User u) {
        if (!u.isEmailVerified()) throw new ApiException(HttpStatus.FORBIDDEN, "Please verify your email address before checking out. We sent you a link when you signed up.");
    }

    private static long cents(BigDecimal d) { return d.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact(); }

    private OrderDto.View toView(CustomerOrder o, String customerEmail, boolean admin) {
        return new OrderDto.View(o.getId(), o.getStatus(), o.getSubtotal(), o.getShipping(), o.getTax(), o.getTotal(),
                o.getRefundedAmount(), o.getShippingAddress(), o.getShippingCarrier(), o.getShippingService(),
                o.getTrackingNumber(), o.getTrackingUrl(), admin ? o.getLabelUrl() : null,
                o.getCreatedAt(), o.getPaidAt(), o.getFulfilledAt(),
                o.getItems().stream().map(i -> new OrderDto.ItemView(i.getItemType(), i.getItemId(), i.getDescription(), i.getUnitPrice(), i.getQuantity())).toList(),
                customerEmail);
    }
}
