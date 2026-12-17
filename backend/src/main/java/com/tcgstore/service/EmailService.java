package com.tcgstore.service;

import com.tcgstore.config.AppProperties;
import com.tcgstore.model.CustomerOrder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/** All outgoing email. None of these methods throws: a mail outage must never undo a payment or shipment. */
@Service
public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private final JavaMailSender mail;
    private final AppProperties props;
    private final Counter failures;

    public EmailService(JavaMailSender mail, AppProperties props, MeterRegistry metrics) {
        this.mail = mail; this.props = props;
        this.failures = Counter.builder("tcg.emails.failed").description("Emails that could not be sent").register(metrics);
    }

    public void sendVerification(String to, String link) {
        send(to, "Confirm your email address", "Welcome! Please confirm your email address by opening this link (valid for 24 hours):\n\n" + link
                + "\n\nIf you didn't create an account, you can ignore this email.\n");
    }

    public void sendPasswordReset(String to, String link) {
        send(to, "Reset your password", "We received a request to reset your password. Open this link within 1 hour to choose a new one:\n\n" + link
                + "\n\nIf you didn't ask for this, you can ignore this email; your password has not changed.\n");
    }

    public void sendPasswordChanged(String to) {
        send(to, "Your password was changed", "The password on your account was just changed. If this wasn't you, reset it right away and contact us.\n");
    }

    public void sendRefund(CustomerOrder o, String customerEmail, BigDecimal amount, boolean full) {
        send(customerEmail, "Refund for order #" + o.getId(), "We've issued a " + (full ? "full" : "partial") + " refund of $" + amount
                + " for order #" + o.getId() + " to your original payment method. It can take 5 to 10 business days to appear.\n");
    }

    public void sendReturnRequestToOwner(CustomerOrder o, String customerEmail, String reason) {
        send(props.ownerEmail(), "Return request for order #" + o.getId(), "Customer " + customerEmail + " asked to return order #" + o.getId()
                + ".\n\nReason:\n" + reason + "\n\n" + summary(o));
    }

    public void sendReturnAcknowledgement(String customerEmail, Long orderId) {
        send(customerEmail, "We got your return request for order #" + orderId,
                "Thanks, we've received your return request and will reply with next steps shortly.\n");
    }

    /** Operational alert to the store owner (failed jobs, etc). */
    public void sendAlert(String subject, String body) { send(props.ownerEmail(), "[Store alert] " + subject, body); }

    /** To the store owner: a paid order needs fulfilling. */
    public void sendOrderPaidToOwner(CustomerOrder o, String customerEmail) {
        send(props.ownerEmail(), "New paid order #" + o.getId() + " - $" + o.getTotal(),
                "Payment received for order #" + o.getId() + "\n\nCustomer: " + customerEmail + "\n\n" + summary(o)
                + "\nShip via: " + nullToDash(o.getShippingCarrier()) + " " + nullToDash(o.getShippingService()) + "\n");
    }

    /** To the customer, once their payment has gone through. */
    public void sendOrderConfirmation(CustomerOrder o, String customerEmail) {
        send(customerEmail, "Thanks for your order #" + o.getId(),
                "Thank you for your order! We've received your payment and will pack it soon.\n\n" + summary(o)
                + "\nIf you need to send something back, see our returns policy and use 'Request a return' on your Orders page.\nYou'll get another email with tracking as soon as it ships.\n");
    }

    /** To the customer, when the order ships. */
    public void sendShipped(CustomerOrder o, String customerEmail) {
        StringBuilder sb = new StringBuilder("Good news: order #" + o.getId() + " is on its way.\n\n");
        if (o.getShippingCarrier() != null) sb.append("Carrier: ").append(o.getShippingCarrier()).append(o.getShippingService() == null ? "" : " " + o.getShippingService()).append("\n");
        if (o.getTrackingNumber() != null) sb.append("Tracking number: ").append(o.getTrackingNumber()).append("\n");
        if (o.getTrackingUrl() != null) sb.append("Track it here: ").append(o.getTrackingUrl()).append("\n");
        sb.append("\nShipping to:\n").append(o.getShippingAddress()).append("\n");
        send(customerEmail, "Your order #" + o.getId() + " has shipped", sb.toString());
    }

    private String summary(CustomerOrder o) {
        StringBuilder sb = new StringBuilder("Items:\n");
        o.getItems().forEach(i -> sb.append(" - ").append(i.getQuantity()).append(" x ").append(i.getDescription())
                .append(" @ $").append(i.getUnitPrice()).append("\n"));
        sb.append("\nSubtotal: $").append(o.getSubtotal()).append("\nShipping: $").append(o.getShipping())
          .append("\nSales tax: $").append(o.getTax()).append("\nTotal: $").append(o.getTotal())
          .append("\n\nShip to:\n").append(o.getShippingAddress()).append("\n");
        return sb.toString();
    }

    private void send(String to, String subject, String text) {
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(props.mailFrom()); m.setTo(to); m.setSubject(subject); m.setText(text);
            mail.send(m);
        } catch (Exception e) {
            failures.increment();
            log.error("Could not send email '{}': {}", subject, e.getMessage());   // recipient deliberately not logged
        }
    }

    private static String nullToDash(String s) { return s == null ? "-" : s; }
}
