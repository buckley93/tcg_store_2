package com.tcgstore.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.tcgstore.config.AppProperties;
import com.tcgstore.dto.AddressDto;
import com.tcgstore.dto.ShippingDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.resilience.ResilientCaller;
import com.tcgstore.model.ItemType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Live carrier rates and label purchase through EasyPost (https://docs.easypost.com).
 * Flow: quote() at checkout -> customer picks a rate -> verifiedRate() re-reads that rate from EasyPost
 * (the price is never taken from the browser) -> buyLabel() when you ship the order.
 */
@Service
public class ShippingService {
    private static final Logger log = LoggerFactory.getLogger(ShippingService.class);

    public record Rate(String shipmentId, String rateId, String carrier, String service, BigDecimal carrierAmount) {}
    public record Label(String carrier, String service, String trackingNumber, String trackingUrl, String labelUrl) {}

    private final AppProperties props;
    private final RestClient http;
    private final ResilientCaller guard;

    public ShippingService(AppProperties props) {
        this.props = props;
        String key = props.shipping().easypostApiKey() == null ? "" : props.shipping().easypostApiKey();
        this.http = RestClient.builder().baseUrl("https://api.easypost.com/v2")
                .requestFactory(ResilientCaller.requestFactory(props.resilience()))
                .defaultHeaders(h -> h.setBasicAuth(key, "")).build();
        // customers wait on these calls at checkout, so retry at most once
        this.guard = ResilientCaller.from("The shipping service", props.resilience(), Math.min(2, props.resilience().maxAttempts()), 0);
    }

    /** Estimated parcel weight in ounces for the given item counts. */
    public double weightOz(Map<ItemType, Integer> qty) {
        var p = props.shipping().parcel();
        double w = p.baseWeightOz()
                + qty.getOrDefault(ItemType.CARD, 0) * p.cardOz()
                + qty.getOrDefault(ItemType.GRADED, 0) * p.gradedOz()
                + qty.getOrDefault(ItemType.MERCH, 0) * p.merchOz();
        return Math.round(w * 10.0) / 10.0;
    }

    public List<ShippingDto.RateOption> quote(AddressDto.Request to, Map<ItemType, Integer> qty) {
        JsonNode shipment = createShipment(to, weightOz(qty));
        List<ShippingDto.RateOption> out = new ArrayList<>();
        for (JsonNode r : shipment.path("rates")) {
            BigDecimal carrier = new BigDecimal(r.path("rate").asText("0"));
            if (carrier.signum() <= 0) continue;
            out.add(new ShippingDto.RateOption(shipment.path("id").asText(), r.path("id").asText(), r.path("carrier").asText(),
                    pretty(r.path("service").asText()), carrier.add(props.shipping().handlingFee()),
                    r.hasNonNull("delivery_days") ? r.path("delivery_days").asInt() : null));
        }
        if (out.isEmpty()) throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "No shipping options were found for that address. Please check it.");
        out.sort(Comparator.comparing(ShippingDto.RateOption::amount));
        return out.size() > 6 ? out.subList(0, 6) : out;
    }

    /** Re-reads the shipment so the price and destination can't be tampered with by the client. */
    public Rate verifiedRate(String shipmentId, String rateId, AddressDto.Request to, Map<ItemType, Integer> qty) {
        JsonNode s = call(() -> http.get().uri("/shipments/{id}", shipmentId).retrieve().body(JsonNode.class), "Could not verify the shipping option");
        String zipQuoted = s.path("to_address").path("zip").asText("");
        if (!zip5(zipQuoted).equals(zip5(to.postalCode())))
            throw new ApiException(HttpStatus.CONFLICT, "The address changed. Please choose a shipping option again.");
        if (Math.abs(s.path("parcel").path("weight").asDouble() - weightOz(qty)) > 0.05)
            throw new ApiException(HttpStatus.CONFLICT, "Your cart changed. Please choose a shipping option again.");
        for (JsonNode r : s.path("rates")) {
            if (rateId.equals(r.path("id").asText()))
                return new Rate(shipmentId, rateId, r.path("carrier").asText(), pretty(r.path("service").asText()),
                        new BigDecimal(r.path("rate").asText("0")));
        }
        throw new ApiException(HttpStatus.CONFLICT, "That shipping option is no longer available. Please choose again.");
    }

    public BigDecimal withHandling(BigDecimal carrierAmount) { return carrierAmount.add(props.shipping().handlingFee()); }

    /** Buys postage for the rate the customer chose. Charged to your EasyPost account. */
    public Label buyLabel(String shipmentId, String rateId) {
        JsonNode s = call(() -> http.post().uri("/shipments/{id}/buy", shipmentId).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("rate", Map.of("id", rateId))).retrieve().body(JsonNode.class), "Could not buy the shipping label", false);
        return new Label(s.path("selected_rate").path("carrier").asText(null), pretty(s.path("selected_rate").path("service").asText("")),
                s.path("tracking_code").asText(null), s.path("tracker").path("public_url").asText(null),
                s.path("postage_label").path("label_url").asText(null));
    }

    private JsonNode createShipment(AddressDto.Request to, double weightOz) {
        var p = props.shipping().parcel();
        Map<String, Object> toAddr = new LinkedHashMap<>();
        toAddr.put("name", to.fullName()); toAddr.put("street1", to.line1());
        if (to.line2() != null && !to.line2().isBlank()) toAddr.put("street2", to.line2());
        toAddr.put("city", to.city()); toAddr.put("state", to.state().toUpperCase()); toAddr.put("zip", to.postalCode()); toAddr.put("country", "US");
        var f = props.shipping().from();
        Map<String, Object> fromAddr = new LinkedHashMap<>();
        fromAddr.put("name", f.name()); fromAddr.put("street1", f.street1());
        if (f.street2() != null && !f.street2().isBlank()) fromAddr.put("street2", f.street2());
        fromAddr.put("city", f.city()); fromAddr.put("state", f.state()); fromAddr.put("zip", f.zip()); fromAddr.put("country", "US");
        if (f.phone() != null && !f.phone().isBlank()) fromAddr.put("phone", f.phone());
        Map<String, Object> parcel = Map.of("length", p.lengthIn(), "width", p.widthIn(), "height", p.heightIn(), "weight", weightOz);
        Map<String, Object> body = Map.of("shipment", Map.of("to_address", toAddr, "from_address", fromAddr, "parcel", parcel));
        return call(() -> http.post().uri("/shipments").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class),
                "Could not get shipping rates. Please check the address.");
    }

    private JsonNode call(java.util.function.Supplier<JsonNode> request, String userMessage) { return call(request, userMessage, true); }

    /** retry=false for anything that must not be repeated automatically (buying postage costs money). */
    private JsonNode call(java.util.function.Supplier<JsonNode> request, String userMessage, boolean retry) {
        try {
            JsonNode n = retry ? guard.call(request) : guard.callOnce(request);
            if (n == null) throw new ApiException(HttpStatus.BAD_GATEWAY, userMessage);
            return n;
        } catch (RestClientResponseException e) {
            log.warn("EasyPost error {}: {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, userMessage);
        } catch (ApiException e) { throw e; }
        catch (Exception e) {
            log.error("EasyPost call failed: {}", e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, userMessage);
        }
    }

    private static String zip5(String z) { String d = z == null ? "" : z.replaceAll("\\D", ""); return d.length() >= 5 ? d.substring(0, 5) : d; }
    private static String pretty(String service) { return service == null ? "" : service.replaceAll("([a-z])([A-Z])", "$1 $2"); }
}
