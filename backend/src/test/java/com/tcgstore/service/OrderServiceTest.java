package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.tcgstore.TestProps;
import com.tcgstore.dto.OrderDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.*;
import com.tcgstore.repository.CustomerOrderRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class OrderServiceTest {
    private CustomerOrderRepository orders;
    private CatalogService catalog;
    private PaymentService payments;
    private ShippingService shipping;
    private TaxService taxes;
    private EmailService email;
    private UserService users;
    private OrderService service;
    private User user;

    @BeforeEach void setUp() {
        orders = mock(CustomerOrderRepository.class);
        catalog = mock(CatalogService.class);
        payments = mock(PaymentService.class);
        shipping = mock(ShippingService.class);
        taxes = mock(TaxService.class);
        email = mock(EmailService.class);
        users = mock(UserService.class);
        service = new OrderService(orders, mock(CartService.class), catalog, mock(AddressService.class), payments, shipping, taxes,
                email, users, TestProps.props(), new SimpleMeterRegistry());
        user = new User();
        user.setId(7L); user.setEmail("buyer@test.com"); user.setEmailVerified(true);
        when(users.require(7L)).thenReturn(user);
    }

    private CustomerOrder order(OrderStatus status) {
        CustomerOrder o = new CustomerOrder();
        o.setId(5L); o.setUserId(7L); o.setStatus(status);
        o.setSubtotal(new BigDecimal("15.00")); o.setShipping(new BigDecimal("4.00")); o.setTax(new BigDecimal("1.00")); o.setTotal(new BigDecimal("20.00"));
        o.setShippingAddress("Jane\n1 Main St"); o.setStripePaymentIntentId("pi_1"); o.setTaxCalculationId("taxcalc_1");
        OrderItem i = new OrderItem();
        i.setOrder(o); i.setItemType(ItemType.CARD); i.setItemId(11L); i.setQuantity(2); i.setDescription("Pikachu - NM"); i.setUnitPrice(new BigDecimal("7.50"));
        o.getItems().add(i);
        when(orders.findById(5L)).thenReturn(Optional.of(o));
        when(orders.findByStripePaymentIntentId("pi_1")).thenReturn(Optional.of(o));
        return o;
    }

    // ---------- payment
    @Test void successfulPaymentMovesToProcessingRecordsTaxAndEmailsBothPartiesOnce() {
        CustomerOrder o = order(OrderStatus.PENDING_PAYMENT);
        when(taxes.record("taxcalc_1", 5L)).thenReturn("txn_1");
        service.markPaid("pi_1");
        service.markPaid("pi_1");   // Stripe retries webhooks; the second call must change nothing
        assertEquals(OrderStatus.PROCESSING, o.getStatus());
        assertEquals("txn_1", o.getTaxTransactionId());
        assertNotNull(o.getPaidAt());
        verify(email, times(1)).sendOrderConfirmation(o, "buyer@test.com");
        verify(email, times(1)).sendOrderPaidToOwner(o, "buyer@test.com");
        verify(taxes, times(1)).record(anyString(), any());
    }

    @Test void cancellingAnUnpaidOrderReturnsStockExactlyOnce() {
        CustomerOrder o = order(OrderStatus.PENDING_PAYMENT);
        service.cancelUnpaid("pi_1");
        service.cancelUnpaid("pi_1");
        assertEquals(OrderStatus.CANCELLED, o.getStatus());
        verify(catalog, times(1)).restock(ItemType.CARD, 11L, 2);
    }

    @Test void aPaidOrderIsNeverCancelledByALateEvent() {
        CustomerOrder o = order(OrderStatus.PROCESSING);
        service.cancelUnpaid("pi_1");
        assertEquals(OrderStatus.PROCESSING, o.getStatus());
        verifyNoInteractions(catalog);
    }

    @Test void checkoutAndQuoteRequireAVerifiedEmail() {
        user.setEmailVerified(false);
        OrderDto.CheckoutRequest r = new OrderDto.CheckoutRequest(null, false, false, null, "shp_1", "rate_1");
        ApiException e = assertThrows(ApiException.class, () -> service.checkout(7L, r));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertThrows(ApiException.class, () -> service.quote(7L, new OrderDto.QuoteRequest(null, "shp_1", "rate_1")));
    }

    // ---------- shipping
    @Test void onlyPaidOrdersCanBeShipped() {
        order(OrderStatus.PENDING_PAYMENT);
        ApiException e = assertThrows(ApiException.class, () -> service.ship(5L, new OrderDto.ShipRequest(false, "USPS", "9400")));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    @Test void manualShippingNeedsATrackingNumber() {
        order(OrderStatus.PROCESSING);
        assertThrows(ApiException.class, () -> service.ship(5L, new OrderDto.ShipRequest(false, "USPS", " ")));
    }

    @Test void shippingWithATrackingNumberFulfillsAndEmailsTheCustomer() {
        CustomerOrder o = order(OrderStatus.PROCESSING);
        service.ship(5L, new OrderDto.ShipRequest(false, "UPS", "1Z999"));
        assertEquals(OrderStatus.FULFILLED, o.getStatus());
        assertEquals("1Z999", o.getTrackingNumber());
        assertEquals("UPS", o.getShippingCarrier());
        verify(email).sendShipped(o, "buyer@test.com");
    }

    @Test void buyingALabelStoresTheTrackingDetails() {
        CustomerOrder o = order(OrderStatus.PROCESSING);
        o.setShipmentId("shp_1"); o.setRateId("rate_1");
        when(shipping.buyLabel("shp_1", "rate_1")).thenReturn(new ShippingService.Label("USPS", "Ground Advantage", "9400111", "https://track/9400111", "https://label.pdf"));
        service.ship(5L, new OrderDto.ShipRequest(true, null, null));
        assertEquals("9400111", o.getTrackingNumber());
        assertEquals("https://label.pdf", o.getLabelUrl());
        assertEquals(OrderStatus.FULFILLED, o.getStatus());
    }

    // ---------- refunds
    @Test void fullRefundMarksRefundedReversesTaxRestocksAndEmails() {
        CustomerOrder o = order(OrderStatus.FULFILLED);
        o.setTaxTransactionId("txn_1");
        service.refund(5L, new OrderDto.RefundRequest(null, true));
        verify(payments).refund(eq("pi_1"), eq(2000L), anyString());
        assertEquals(OrderStatus.REFUNDED, o.getStatus());
        assertEquals(0, new BigDecimal("20.00").compareTo(o.getRefundedAmount()));
        verify(taxes).reverseFull("txn_1", 5L);
        verify(catalog).restock(ItemType.CARD, 11L, 2);
        verify(email).sendRefund(eq(o), eq("buyer@test.com"), any(), eq(true));
    }

    @Test void partialRefundKeepsTheOrderOpenAndDoesNotRestock() {
        CustomerOrder o = order(OrderStatus.FULFILLED);
        service.refund(5L, new OrderDto.RefundRequest(new BigDecimal("5.00"), true));
        verify(payments).refund(eq("pi_1"), eq(500L), anyString());
        assertEquals(OrderStatus.FULFILLED, o.getStatus());
        assertEquals(0, new BigDecimal("5.00").compareTo(o.getRefundedAmount()));
        verifyNoInteractions(catalog);
        verify(taxes, never()).reverseFull(any(), any());
    }

    @Test void cannotRefundMoreThanIsLeftOrAnUnpaidOrder() {
        order(OrderStatus.FULFILLED);
        assertThrows(ApiException.class, () -> service.refund(5L, new OrderDto.RefundRequest(new BigDecimal("20.01"), false)));
        assertThrows(ApiException.class, () -> service.refund(5L, new OrderDto.RefundRequest(new BigDecimal("0"), false)));
        order(OrderStatus.PENDING_PAYMENT);
        assertThrows(ApiException.class, () -> service.refund(5L, new OrderDto.RefundRequest(null, false)));
        verifyNoInteractions(payments);
    }

    @Test void refundsMadeInTheStripeDashboardAreRecordedOnceAndNeverRestockAutomatically() {
        CustomerOrder o = order(OrderStatus.FULFILLED);
        service.applyRefundFromWebhook("pi_1", 2000);
        service.applyRefundFromWebhook("pi_1", 2000);   // duplicate delivery
        assertEquals(OrderStatus.REFUNDED, o.getStatus());
        verify(email, times(1)).sendRefund(any(), anyString(), any(), anyBoolean());
        verifyNoInteractions(catalog);
    }

    // ---------- returns
    @Test void returnRequestsOnlyForShippedOrdersAndEmailBothSides() {
        order(OrderStatus.PROCESSING);
        assertThrows(ApiException.class, () -> service.requestReturn(7L, 5L, "wrong card"));
        CustomerOrder o = order(OrderStatus.FULFILLED);
        service.requestReturn(7L, 5L, "arrived bent");
        verify(email).sendReturnRequestToOwner(o, "buyer@test.com", "arrived bent");
        verify(email).sendReturnAcknowledgement("buyer@test.com", 5L);
    }

    @Test void someoneElsesOrderLooksLikeItDoesNotExist() {
        order(OrderStatus.FULFILLED);
        ApiException e = assertThrows(ApiException.class, () -> service.requestReturn(99L, 5L, "x"));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
    }
}
