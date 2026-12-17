package com.tcgstore.service;

import com.stripe.exception.StripeException;
import com.stripe.model.Customer;
import com.stripe.model.PaymentIntent;
import com.stripe.model.PaymentMethod;
import com.stripe.model.Refund;
import com.stripe.param.RefundCreateParams;
import com.stripe.model.SetupIntent;
import com.stripe.net.RequestOptions;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.PaymentMethodListParams;
import com.stripe.param.SetupIntentCreateParams;
import com.tcgstore.dto.PaymentDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.CustomerOrder;
import com.tcgstore.model.SavedPaymentMethod;
import com.tcgstore.model.User;
import com.tcgstore.repository.SavedPaymentMethodRepository;
import com.tcgstore.repository.UserRepository;
import java.math.RoundingMode;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * All Stripe calls live here. Card numbers are entered into Stripe's own fields in the browser
 * and never reach this server; we only keep Stripe's token (pm_...) plus brand/last4 for display.
 */
@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private final UserRepository users;
    private final SavedPaymentMethodRepository methods;

    public PaymentService(UserRepository users, SavedPaymentMethodRepository methods) { this.users = users; this.methods = methods; }

    @Transactional
    public String ensureCustomer(User u) {
        if (u.getStripeCustomerId() != null) return u.getStripeCustomerId();
        try {
            Customer c = Customer.create(CustomerCreateParams.builder().setEmail(u.getEmail()).putMetadata("userId", u.getId().toString()).build());
            u.setStripeCustomerId(c.getId());
            users.save(u);
            return c.getId();
        } catch (StripeException e) { throw stripeError(e); }
    }

    @Transactional
    public PaymentDto.SetupIntentResponse createSetupIntent(User u) {
        try {
            SetupIntent si = SetupIntent.create(SetupIntentCreateParams.builder()
                    .setCustomer(ensureCustomer(u)).addPaymentMethodType("card")
                    .setUsage(SetupIntentCreateParams.Usage.OFF_SESSION).build());
            return new PaymentDto.SetupIntentResponse(si.getClientSecret());
        } catch (StripeException e) { throw stripeError(e); }
    }

    /** Pulls the customer's cards from Stripe into our table (call after a successful SetupIntent). */
    @Transactional
    public List<PaymentDto.MethodResponse> sync(User u) {
        try {
            var list = PaymentMethod.list(PaymentMethodListParams.builder()
                    .setCustomer(ensureCustomer(u)).setType(PaymentMethodListParams.Type.CARD).build());
            for (PaymentMethod pm : list.getData()) {
                if (methods.findByStripePaymentMethodId(pm.getId()).isPresent()) continue;
                SavedPaymentMethod s = new SavedPaymentMethod();
                s.setUserId(u.getId()); s.setStripePaymentMethodId(pm.getId());
                s.setBrand(pm.getCard().getBrand()); s.setLast4(pm.getCard().getLast4());
                s.setExpMonth(pm.getCard().getExpMonth().intValue()); s.setExpYear(pm.getCard().getExpYear().intValue());
                methods.save(s);
            }
            return list(u.getId());
        } catch (StripeException e) { throw stripeError(e); }
    }

    public List<PaymentDto.MethodResponse> list(Long userId) {
        return methods.findByUserId(userId).stream()
                .map(s -> new PaymentDto.MethodResponse(s.getId(), s.getBrand(), s.getLast4(), s.getExpMonth(), s.getExpYear())).toList();
    }

    @Transactional
    public void remove(Long userId, Long id) {
        SavedPaymentMethod s = methods.findByIdAndUserId(id, userId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Card not found"));
        try { PaymentMethod.retrieve(s.getStripePaymentMethodId()).detach(); }
        catch (StripeException e) { log.warn("Detach failed for {}: {}", s.getStripePaymentMethodId(), e.getMessage()); }
        methods.delete(s);
    }

    public PaymentIntent createIntent(User u, CustomerOrder order, boolean saveCard, Long savedMethodId) {
        try {
            PaymentIntentCreateParams.Builder b = PaymentIntentCreateParams.builder()
                    .setAmount(order.getTotal().setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact())
                    .setCurrency("usd").setCustomer(ensureCustomer(u))
                    .setReceiptEmail(u.getEmail())
                    .putMetadata("orderId", order.getId().toString());
            if (savedMethodId != null) {
                SavedPaymentMethod s = methods.findByIdAndUserId(savedMethodId, u.getId())
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Saved card not found"));
                b.setPaymentMethod(s.getStripePaymentMethodId()).addPaymentMethodType("card");
            } else {
                b.setAutomaticPaymentMethods(PaymentIntentCreateParams.AutomaticPaymentMethods.builder().setEnabled(true).build());
                if (saveCard) b.setSetupFutureUsage(PaymentIntentCreateParams.SetupFutureUsage.OFF_SESSION);
            }
            return PaymentIntent.create(b.build(), RequestOptions.builder().setIdempotencyKey("order-" + order.getId()).build());
        } catch (StripeException e) { throw stripeError(e); }
    }

    /** Refunds part or all of a payment. The idempotency key stops a double-click from refunding twice. */
    public void refund(String paymentIntentId, long cents, String idempotencyKey) {
        try {
            Refund.create(RefundCreateParams.builder().setPaymentIntent(paymentIntentId).setAmount(cents).build(),
                    RequestOptions.builder().setIdempotencyKey(idempotencyKey).build());
        } catch (StripeException e) { throw stripeError(e); }
    }

    public void cancelIntent(String paymentIntentId) {
        try { PaymentIntent.retrieve(paymentIntentId).cancel(); }
        catch (Exception e) { log.warn("Could not cancel {}: {}", paymentIntentId, e.getMessage()); }
    }

    private ApiException stripeError(StripeException e) {
        log.error("Stripe error: {}", e.getMessage());
        return new ApiException(HttpStatus.BAD_GATEWAY, "Payment provider error. Please try again.");
    }
}
