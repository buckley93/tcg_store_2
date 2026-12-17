package com.tcgstore.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.tcgstore.config.AppProperties;
import com.tcgstore.dto.CatalogDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.resilience.ResilientCaller;
import com.tcgstore.model.GradingCompany;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Graded-card values and card search from the PriceCharting API (https://www.pricecharting.com/api-documentation).
 * Needs a paid PriceCharting subscription. Limits: one request per second (enforced here), prices come back in pennies.
 *
 * Note PriceCharting's terms: the API data is licensed for internal use; making their price data available to other
 * people inside an application needs a commercial licence from them. See the README before enabling auto-pricing.
 */
@Service
public class PriceChartingService {
    private static final Logger log = LoggerFactory.getLogger(PriceChartingService.class);

    public record Product(String id, String name, String number, String set, String tcgPlayerId, JsonNode raw) {}
    public record Suggestion(BigDecimal marketValue, BigDecimal suggestedPrice) {}

    private final AppProperties props;
    private final RestClient http;
    private final ResilientCaller guard;   // retries, the 1-request-per-second gap PriceCharting requires, and a circuit breaker

    public PriceChartingService(AppProperties props) {
        this.props = props;
        this.http = RestClient.builder().baseUrl(props.priceCharting().baseUrl())
                .requestFactory(ResilientCaller.requestFactory(props.resilience())).build();
        this.guard = ResilientCaller.from("PriceCharting", props.resilience(), props.resilience().maxAttempts(), props.resilience().chartingMinIntervalMs());
    }

    public boolean enabled() { return props.priceCharting().apiKey() != null && !props.priceCharting().apiKey().isBlank(); }

    /** Pokemon cards matching a text search (name, set, number), best matches first. Max 20. */
    public List<CatalogDto.Hit> search(String query) {
        requireEnabled();
        JsonNode root = get("/products?t={t}&q={q}", token(), query.trim() + " pokemon");
        List<CatalogDto.Hit> hits = new ArrayList<>();
        for (JsonNode p : root.path("products")) {
            String set = p.path("console-name").asText("");
            if (!set.toLowerCase().startsWith("pokemon")) continue;     // ignore video games, sports cards, etc.
            String[] nn = splitName(p.path("product-name").asText(""));
            hits.add(new CatalogDto.Hit(p.path("id").asText(), nn[0], nn[1], set));
        }
        return hits;
    }

    public Optional<Product> product(String id) {
        requireEnabled();
        JsonNode p = get("/product?t={t}&id={id}", token(), id);
        if (!"success".equals(p.path("status").asText())) return Optional.empty();
        String[] nn = splitName(p.path("product-name").asText(""));
        String tcg = p.hasNonNull("tcg-id") ? p.path("tcg-id").asText() : null;
        return Optional.of(new Product(p.path("id").asText(id), nn[0], nn[1], p.path("console-name").asText(null), tcg, p));
    }

    /**
     * Finds the PriceCharting product for a card chosen from the catalog search. Candidates are matched on card number and
     * set, then confirmed by comparing PriceCharting's own TCGplayer id with ours. A match that can't be confirmed is only
     * accepted when it is the single unambiguous candidate.
     */
    public Optional<String> findProductId(String name, String set, String number, String tcgPlayerId) {
        if (!enabled() || name == null || name.isBlank()) return Optional.empty();
        List<CatalogDto.Hit> hits = search(name + " " + (set == null ? "" : set));
        String wantNum = normNumber(number);
        String wantSet = normSet(set);
        List<CatalogDto.Hit> sameNumber = hits.stream().filter(h -> normNumber(h.number()).equals(wantNum)).toList();
        List<CatalogDto.Hit> sameSet = sameNumber.stream().filter(h -> setsMatch(wantSet, normSet(h.set()))).toList();
        // check the most likely candidates first, at most four (each check is a 1 second API call)
        List<CatalogDto.Hit> order = new ArrayList<>(sameSet);
        sameNumber.stream().filter(h -> !sameSet.contains(h)).forEach(order::add);
        for (CatalogDto.Hit h : order.stream().limit(4).toList()) {
            Optional<Product> p = product(h.pcId());
            if (p.isPresent() && tcgPlayerId != null && tcgPlayerId.equals(p.get().tcgPlayerId())) return Optional.of(h.pcId());
        }
        return sameSet.size() == 1 ? Optional.of(sameSet.get(0).pcId()) : Optional.empty();
    }

    private static boolean setsMatch(String a, String b) { return a.isEmpty() || b.isEmpty() || a.equals(b) || a.contains(b) || b.contains(a); }

    /** "004/102" -> "4", "SWSH001" -> "swsh001", null -> "". */
    static String normNumber(String n) {
        if (n == null) return "";
        String t = n.contains("/") ? n.substring(0, n.indexOf('/')) : n;
        t = t.trim().toLowerCase();
        String stripped = t.replaceFirst("^0+(?=.)", "");
        return stripped;
    }

    /** "Pokemon Base Set" and "Base Set" both become "baseset". */
    static String normSet(String s) {
        if (s == null) return "";
        return s.toLowerCase().replaceFirst("^pokemon\\s+", "").replaceAll("[^a-z0-9]", "");
    }

    public static String imageFor(String tcgPlayerId) {
        return tcgPlayerId == null ? null : "https://product-images.tcgplayer.com/fit-in/437x610/" + tcgPlayerId + ".jpg";
    }

    /** What this slab is worth right now, and that value times the configured markup. Empty if PriceCharting has no value for it. */
    public Optional<Suggestion> suggestedPrice(String priceChartingId, GradingCompany company, BigDecimal grade, boolean blackLabel) {
        return product(priceChartingId).flatMap(p -> priceFor(p.raw(), company, grade, blackLabel))
                .map(v -> new Suggestion(v, v.multiply(props.priceCharting().gradedMarkup()).setScale(2, RoundingMode.HALF_UP)));
    }

    // ---------------------------------------------------------------- pure helpers (unit tested)

    /** Which PriceCharting price field holds the value for this grade. Null = PriceCharting doesn't track it. */
    static String keyFor(GradingCompany company, BigDecimal grade, boolean blackLabel) {
        double g = grade.doubleValue();
        if (g == 10) {
            return switch (company) {
                case PSA -> "manual-only-price";                                        // PSA 10
                case BGS -> blackLabel ? "condition-20-price" : "bgs-10-price";         // BGS 10 Black Label / BGS 10
                case TAG -> "condition-21-price";                                       // TAG 10
            };
        }
        // below 10 PriceCharting prices by grade across all grading companies
        if (g == 9.5) return "box-only-price";
        if (g == 9) return "graded-price";
        if (g == 8 || g == 8.5) return "new-price";
        if (g == 7 || g == 7.5) return "cib-price";
        if (g == 6) return "condition-16-price";
        if (g == 5) return "condition-15-price";
        if (g == 4) return "condition-14-price";
        if (g == 3) return "condition-13-price";
        if (g == 2) return "condition-10-price";
        if (g == 1) return "condition-9-price";
        return null;
    }

    /** Reads the value out of a /product response. PriceCharting sends whole pennies; zero or missing means no data. */
    public static Optional<BigDecimal> priceFor(JsonNode product, GradingCompany company, BigDecimal grade, boolean blackLabel) {
        String key = keyFor(company, grade, blackLabel);
        if (key == null) return Optional.empty();
        JsonNode v = product.path(key);
        if (!v.isNumber() || v.asLong() <= 0) return Optional.empty();
        return Optional.of(BigDecimal.valueOf(v.asLong(), 2));
    }

    /** "Charizard #4" -> ["Charizard", "4"]. */
    static String[] splitName(String productName) {
        int i = productName.lastIndexOf(" #");
        return i < 0 ? new String[] { productName, null } : new String[] { productName.substring(0, i), productName.substring(i + 2).trim() };
    }

    // ---------------------------------------------------------------- HTTP

    private String token() { return props.priceCharting().apiKey(); }

    private void requireEnabled() {
        if (!enabled()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PriceCharting is not set up. Add PRICECHARTING_API_KEY, or enter the details by hand.");
    }

    private JsonNode get(String template, Object... vars) {
        try {
            JsonNode n = guard.call(() -> http.get().uri(template, vars).retrieve().body(JsonNode.class));
            if (n == null) throw new ApiException(HttpStatus.BAD_GATEWAY, "PriceCharting returned nothing");
            return n;
        } catch (ApiException e) { throw e; }
        catch (RestClientResponseException e) {
            // never log the exception message: it contains the URL, and the URL contains the API token
            log.warn("PriceCharting returned HTTP {}", e.getStatusCode().value());
            if (e.getStatusCode().value() == 429) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "PriceCharting's request limit was reached. Try again in a minute.");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PriceCharting lookup failed (HTTP " + e.getStatusCode().value() + "). Check the API key and subscription.");
        } catch (Exception e) {
            log.warn("PriceCharting call failed: {}", e.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not reach PriceCharting");
        }
    }
}
