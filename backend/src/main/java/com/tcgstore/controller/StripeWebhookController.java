package com.tcgstore.controller;

import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Charge;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.net.Webhook;
import com.tcgstore.config.AppProperties;
import com.tcgstore.service.OrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Stripe calls this after a payment. This is what flips an order to PROCESSING and emails the owner. */
@RestController
public class StripeWebhookController {
    private final OrderService orders;
    private final AppProperties props;
    public StripeWebhookController(OrderService orders, AppProperties props) { this.orders = orders; this.props = props; }

    @PostMapping("/api/stripe/webhook")
    public ResponseEntity<String> handle(@RequestBody String payload, @RequestHeader("Stripe-Signature") String signature) throws Exception {
        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, props.stripe().webhookSecret());
        } catch (SignatureVerificationException e) {
            return ResponseEntity.badRequest().body("Invalid signature");
        }
        StripeObject obj = event.getDataObjectDeserializer().getObject()
                .orElse(event.getDataObjectDeserializer().deserializeUnsafe());
        if (obj instanceof PaymentIntent pi) {
            switch (event.getType()) {
                case "payment_intent.succeeded" -> orders.markPaid(pi.getId());
                case "payment_intent.canceled" -> orders.cancelUnpaid(pi.getId());
                default -> { }
            }
        }
        if (obj instanceof Charge c && "charge.refunded".equals(event.getType()) && c.getAmountRefunded() != null) {
            orders.applyRefundFromWebhook(c.getPaymentIntent(), c.getAmountRefunded());
        }
        return ResponseEntity.ok("ok");
    }
}
