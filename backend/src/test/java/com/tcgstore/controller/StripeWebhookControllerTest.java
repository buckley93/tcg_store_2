package com.tcgstore.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tcgstore.TestProps;
import com.tcgstore.service.OrderService;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class StripeWebhookControllerTest {
    private static final String SECRET = "whsec_test";   // same as TestProps
    private OrderService orders;
    private MockMvc mvc;

    @BeforeEach void setUp() {
        orders = mock(OrderService.class);
        mvc = MockMvcBuilders.standaloneSetup(new StripeWebhookController(orders, TestProps.props())).build();
    }

    private static String sign(String payload) throws Exception {
        long t = System.currentTimeMillis() / 1000;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "t=" + t + ",v1=" + HexFormat.of().formatHex(mac.doFinal((t + "." + payload).getBytes(StandardCharsets.UTF_8)));
    }


    @Test void aForgedSignatureIsRejectedAndChangesNothing() throws Exception {
        String payload = "{\"id\":\"evt_1\",\"object\":\"event\",\"type\":\"payment_intent.succeeded\",\"data\":{\"object\":{\"id\":\"pi_123\",\"object\":\"payment_intent\"}}}";
        mvc.perform(post("/api/stripe/webhook").contentType(MediaType.APPLICATION_JSON).header("Stripe-Signature", "t=1,v1=deadbeef").content(payload))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(orders);
    }

    @Test void aSignedPaymentSucceededEventMarksTheOrderPaid() throws Exception {
        String payload = "{\"id\":\"evt_1\",\"object\":\"event\",\"type\":\"payment_intent.succeeded\",\"data\":{\"object\":{\"id\":\"pi_123\",\"object\":\"payment_intent\"}}}";
        mvc.perform(post("/api/stripe/webhook").contentType(MediaType.APPLICATION_JSON).header("Stripe-Signature", sign(payload)).content(payload))
                .andExpect(status().isOk());
        verify(orders).markPaid("pi_123");
    }

    @Test void aSignedCancelEventReleasesTheOrder() throws Exception {
        String payload = "{\"id\":\"evt_2\",\"object\":\"event\",\"type\":\"payment_intent.canceled\",\"data\":{\"object\":{\"id\":\"pi_456\",\"object\":\"payment_intent\"}}}";
        mvc.perform(post("/api/stripe/webhook").contentType(MediaType.APPLICATION_JSON).header("Stripe-Signature", sign(payload)).content(payload))
                .andExpect(status().isOk());
        verify(orders).cancelUnpaid("pi_456");
    }

    @Test void aSignedRefundEventIsRecorded() throws Exception {
        String payload = "{\"id\":\"evt_3\",\"object\":\"event\",\"type\":\"charge.refunded\",\"data\":{\"object\":{\"id\":\"ch_1\",\"object\":\"charge\",\"payment_intent\":\"pi_123\",\"amount_refunded\":500}}}";
        mvc.perform(post("/api/stripe/webhook").contentType(MediaType.APPLICATION_JSON).header("Stripe-Signature", sign(payload)).content(payload))
                .andExpect(status().isOk());
        verify(orders).applyRefundFromWebhook("pi_123", 500L);
    }
}
