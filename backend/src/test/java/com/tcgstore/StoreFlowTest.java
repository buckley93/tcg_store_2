package com.tcgstore;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tcgstore.service.EmailService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * End-to-end through the real security chain, JPA and the Liquibase migrations against a real PostgreSQL.
 * Needs Docker; it is skipped automatically when Docker isn't available.
 * Also proves the migrations match the entities (ddl-auto=validate would fail the context otherwise).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "app.jwt-secret=integration-test-secret-integration-test-secret",
        "app.encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "app.admin-email=admin@test.com",
        "app.admin-password=Admin-Password-1",
        "app.security.auth-requests-per-minute=1000",
        "app.stripe.secret-key=sk_test_x",
        "app.stripe.webhook-secret=whsec_x"
})
class StoreFlowTest {
    @Container @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean EmailService email;

    private JsonNode body(MvcResult r) throws Exception { return json.readTree(r.getResponse().getContentAsString()); }

    private String register(String email, String password) throws Exception {
        return body(mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"firstName\":\"T\",\"lastName\":\"User\",\"acceptedTerms\":true}"))
                .andExpect(status().isOk()).andReturn()).get("accessToken").asText();
    }

    private ResultActionsHelper login(String email, String password) throws Exception {
        return new ResultActionsHelper(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")).andReturn());
    }

    private record ResultActionsHelper(MvcResult result) { int status() { return result.getResponse().getStatus(); } }

    private String bearer(String token) { return "Bearer " + token; }

    @Test void migrationsMatchEntitiesAndTheStorefrontWorksEndToEnd() throws Exception {
        String customer = register("shopper@test.com", "password123");
        String admin = body(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin@test.com\",\"password\":\"Admin-Password-1\"}")).andExpect(status().isOk()).andReturn()).get("accessToken").asText();

        // anonymous users can browse but not use carts
        mvc.perform(get("/api/cart")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/merch")).andExpect(status().isOk());

        // customers cannot reach admin endpoints; admins can
        mvc.perform(get("/api/admin/merch").header("Authorization", bearer(customer))).andExpect(status().isForbidden());
        long merchId = body(mvc.perform(post("/api/admin/merch").header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Pikachu Plush\",\"description\":\"soft\",\"price\":12.50,\"quantity\":3}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Pikachu Plush")).andReturn()).get("id").asLong();

        // the product shows up publicly, and a customer can fill a saved cart within stock
        mvc.perform(get("/api/merch")).andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("Pikachu Plush"));
        mvc.perform(post("/api/cart/items").header("Authorization", bearer(customer)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"itemType\":\"MERCH\",\"itemId\":" + merchId + ",\"quantity\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subtotal").value(25.00));
        mvc.perform(post("/api/cart/items").header("Authorization", bearer(customer)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"itemType\":\"MERCH\",\"itemId\":" + merchId + ",\"quantity\":5}"))
                .andExpect(status().isConflict());   // only 3 in stock

        // an unverified email cannot check out
        mvc.perform(post("/api/orders/quote").header("Authorization", bearer(customer)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"address\":{\"fullName\":\"A B\",\"line1\":\"1 Main St\",\"city\":\"Highland\",\"state\":\"IN\",\"postalCode\":\"46322\",\"country\":\"US\"},\"shipmentId\":\"shp_1\",\"rateId\":\"rate_1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test void signUpRequiresAcceptingTheTermsAndRejectsDuplicates() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"noterms@test.com\",\"password\":\"password123\",\"acceptedTerms\":false}")).andExpect(status().isBadRequest());
        register("dupe@test.com", "password123");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"dupe@test.com\",\"password\":\"password123\",\"acceptedTerms\":true}")).andExpect(status().isConflict());
    }

    @Test void emailVerificationLinkVerifiesTheAccount() throws Exception {
        String token = register("verify@test.com", "password123");
        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(email).sendVerification(eq("verify@test.com"), link.capture());
        String raw = link.getValue().substring(link.getValue().indexOf("token=") + 6);
        mvc.perform(get("/api/me").header("Authorization", bearer(token))).andExpect(jsonPath("$.emailVerified").value(false));
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + raw + "\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", bearer(token))).andExpect(jsonPath("$.emailVerified").value(true));
        // links are single-use
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + raw + "\"}")).andExpect(status().isBadRequest());
    }

    @Test void passwordResetFlowChangesThePassword() throws Exception {
        register("reset@test.com", "old-password-1");
        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"reset@test.com\"}")).andExpect(status().isOk());
        // an unknown address gets the very same answer
        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"nobody@test.com\"}")).andExpect(status().isOk());

        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(email).sendPasswordReset(eq("reset@test.com"), link.capture());
        String raw = link.getValue().substring(link.getValue().indexOf("token=") + 6);

        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + raw + "\",\"newPassword\":\"new-password-1\"}")).andExpect(status().isOk());
        assertNotEquals(200, login("reset@test.com", "old-password-1").status());
        org.junit.jupiter.api.Assertions.assertEquals(200, login("reset@test.com", "new-password-1").status());
        // the link only works once
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + raw + "\",\"newPassword\":\"another-password-1\"}")).andExpect(status().isBadRequest());
    }

    @Test void repeatedWrongPasswordsLockTheAccount() throws Exception {
        register("lock@test.com", "password123");
        for (int i = 0; i < 5; i++) org.junit.jupiter.api.Assertions.assertEquals(401, login("lock@test.com", "wrong-wrong").status());
        org.junit.jupiter.api.Assertions.assertEquals(429, login("lock@test.com", "password123").status());   // locked even with the right password
    }
}
