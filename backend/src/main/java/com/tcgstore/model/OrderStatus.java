package com.tcgstore.model;
public enum OrderStatus {
    PENDING_PAYMENT,   // created, waiting for Stripe
    PROCESSING,        // paid, being fulfilled
    FULFILLED,         // shipped / handed over
    CANCELLED,         // payment failed or expired, stock returned
    REFUNDED           // fully refunded after payment
}
