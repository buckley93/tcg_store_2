package com.tcgstore.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.tcgstore.config.AppProperties;
import com.tcgstore.dto.CatalogDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.exception.ProviderUnavailableException;
import com.tcgstore.resilience.ResilientCaller;
import com.tcgstore.model.CardCondition;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;

/**
 * Condition-specific prices from the PokemonPriceTracker API (https://www.pokemonpricetracker.com/docs).
 * Each condition (Near Mint, Lightly Played, Moderately Played, Damaged) is requested on its own, so LP/MP/DMG
 * come from that condition's own market data. They are never derived by multiplying the NM price.
 * If the provider has no data for a condition, no price is returned and the row keeps its last price.
 */
@Service
public class PriceTrackerService {
    private static final Logger log = LoggerFactory.getLogger(PriceTrackerService.class);
    private static final Map<CardCondition, String> LABEL = Map.of(
            CardCondition.NM, "Near Mint", CardCondition.LP, "Lightly Played",
            CardCondition.MP, "Moderately Played", CardCondition.DMG, "Damaged");
    private static final List<String> AUTO_ORDER = List.of("Normal", "Holofoil", "Reverse Holofoil",
            "1st Edition Holofoil", "1st Edition Normal", "Unlimited Holofoil", "Unlimited Normal");

    public record CardMeta(String tcgPlayerId, String name, String setName, String number, String imageUrl) {}

    private final RestClient http;
    private final ResilientCaller guard;   // timeouts are on the HTTP client; this adds retries, a call gap and a circuit breaker

    public PriceTrackerService(AppProperties props) {
        RestClient.Builder b = RestClient.builder().baseUrl(props.priceTracker().baseUrl())
                .requestFactory(ResilientCaller.requestFactory(props.resilience()));
        this.guard = ResilientCaller.from("The price provider", props.resilience(), props.resilience().maxAttempts(), props.resilience().trackerMinIntervalMs());
        String key = props.priceTracker().apiKey();
        if (key != null && !key.isBlank()) b.defaultHeader("Authorization", "Bearer " + key);
        this.http = b.build();
    }

    public Optional<CardMeta> fetchMeta(String tcgPlayerId) {
        return fetchCard(tcgPlayerId, null).map(c -> new CardMeta(tcgPlayerId, text(c, "name"),
                firstNonBlank(text(c, "setName"), c.path("set").path("name").asText(null), text(c, "set")),
                firstNonBlank(text(c, "cardNumber"), text(c, "number")),
                firstNonBlank(text(c, "imageCdnUrl800"), text(c, "imageCdnUrl"), text(c, "imageUrl"),
                        "https://product-images.tcgplayer.com/fit-in/437x610/" + tcgPlayerId + ".jpg")));
    }

    /** Market price for exactly this condition, or empty if the provider has none (never an estimate). */
    public Optional<BigDecimal> priceFor(String tcgPlayerId, String variant, CardCondition condition) {
        String label = LABEL.get(condition);
        Optional<JsonNode> card = fetchCard(tcgPlayerId, label);
        if (card.isEmpty()) return Optional.empty();
        JsonNode variants = card.get().path("prices").path("variants");
        if (!variants.isObject()) return Optional.empty();

        boolean auto = variant == null || variant.isBlank() || variant.equalsIgnoreCase("auto");
        if (!auto) return pick(variants, variant, label);
        for (String v : AUTO_ORDER) {
            Optional<BigDecimal> p = pick(variants, v, label);
            if (p.isPresent()) return p;
        }
        Iterator<String> names = variants.fieldNames();
        while (names.hasNext()) {
            Optional<BigDecimal> p = pick(variants, names.next(), label);
            if (p.isPresent()) return p;
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ catalog search (admin "add by name")

    private record Cached(Object value, long expiresAt) {}
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    /** Same lookup within a day returns the cached answer: the provider bills credits per card requested. */
    @SuppressWarnings("unchecked")
    private <T> T cached(String key, Supplier<T> load) {
        Cached c = cache.get(key);
        if (c != null && c.expiresAt() > System.currentTimeMillis()) return (T) c.value();
        T v = load.get();
        if (cache.size() > 500) cache.clear();
        cache.put(key, new Cached(v, System.currentTimeMillis() + 24L * 3600 * 1000));
        return v;
    }

    /**
     * Every printing matching a name (and optionally one set), a page at a time. Costs about one credit per card
     * requested, so keep pages small. Searching by set alone is allowed.
     */
    public CatalogDto.Page search(String query, String setName, int offset, int limit) {
        String q = query == null ? "" : query.trim();
        String set = setName == null ? "" : setName.trim();
        String key = "search|" + q.toLowerCase() + "|" + set.toLowerCase() + "|" + offset + "|" + limit;
        return cached(key, () -> {
            JsonNode root = call(() -> set.isEmpty()
                    ? http.get().uri("/cards?search={q}&limit={l}&offset={o}", q, limit, offset).retrieve().body(JsonNode.class)
                    : q.isEmpty()
                        ? http.get().uri("/cards?setName={s}&limit={l}&offset={o}", set, limit, offset).retrieve().body(JsonNode.class)
                        : http.get().uri("/cards?search={q}&setName={s}&limit={l}&offset={o}", q, set, limit, offset).retrieve().body(JsonNode.class));
            List<CatalogDto.Printing> items = parsePrintings(root.path("data"));
            JsonNode meta = root.path("metadata");
            int total = meta.path("total").asInt(items.size());
            boolean hasMore = meta.has("hasMore") ? meta.path("hasMore").asBoolean() : offset + items.size() < total;
            return new CatalogDto.Page(items, total, hasMore);
        });
    }

    /** All set names, for the "narrow to one set" dropdown. */
    public List<String> sets() {
        return cached("sets", () -> {
            JsonNode root = call(() -> http.get().uri("/sets").retrieve().body(JsonNode.class));
            TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (JsonNode s : root.path("data")) { String n = text(s, "name"); if (n != null && !n.isBlank()) names.add(n); }
            return new ArrayList<>(names);
        });
    }

    // ------------------------------------------------------------------ catalog download (sets and whole-set fetch)

    /** A set as listed by the provider. */
    public record SetInfo(String providerId, String name, Integer cardCount, LocalDate releaseDate, String language) {}
    /** Every card of one set, and the credits the provider charged for it. */
    public record SetDownload(List<CatalogDto.Printing> cards, int credits, boolean complete) {}

    /** Every set the provider knows about (fresh, not cached). Used to spot newly released sets. */
    public List<SetInfo> listSets() {
        return parseSets(call(() -> http.get().uri("/sets").retrieve().body(JsonNode.class)));
    }

    /**
     * Downloads every card in a set with one request (fetchAllInSet). The provider bills one credit per card in the set,
     * so call this only when you mean to keep the result.
     */
    public SetDownload fetchSet(String providerId, String setName) {
        JsonNode root = call(() -> http.get().uri("/cards?setId={id}&fetchAllInSet=true", providerId).retrieve().body(JsonNode.class));
        List<CatalogDto.Printing> cards = parsePrintings(root.path("data"));
        if (cards.isEmpty() && setName != null && !setName.isBlank()) {
            root = call(() -> http.get().uri("/cards?setName={n}&fetchAllInSet=true", setName).retrieve().body(JsonNode.class));
            cards = parsePrintings(root.path("data"));
        }
        JsonNode meta = root.path("metadata");
        int credits = meta.path("apiCallsConsumed").path("total").asInt(cards.size());
        boolean complete = !meta.has("fetchedAllCards") || meta.path("fetchedAllCards").asBoolean();
        return new SetDownload(cards, credits, complete);
    }

    static List<SetInfo> parseSets(JsonNode root) {
        List<SetInfo> out = new ArrayList<>();
        for (JsonNode s : root.path("data")) {
            String id = firstNonBlank(idText(s, "tcgPlayerId"), idText(s, "id"));
            String name = text(s, "name");
            if (id == null || name == null || name.isBlank()) continue;
            JsonNode count = s.hasNonNull("cardCount") ? s.get("cardCount") : s.hasNonNull("totalCards") ? s.get("totalCards") : s.get("count");
            LocalDate released = null;
            String rd = firstNonBlank(text(s, "releaseDate"), text(s, "releasedAt"));
            if (rd != null && rd.length() >= 10) { try { released = LocalDate.parse(rd.substring(0, 10)); } catch (Exception ignored) { } }
            out.add(new SetInfo(id, name, count != null && count.isNumber() ? count.asInt() : null, released, text(s, "language")));
        }
        return out;
    }

    static List<CatalogDto.Printing> parsePrintings(JsonNode data) {
        List<CatalogDto.Printing> items = new ArrayList<>();
        if (!data.isArray()) return items;
        for (JsonNode c : data) {
            String id = idText(c, "tcgPlayerId");
            if (id == null) continue;
            JsonNode market = c.path("prices").path("market");
            items.add(new CatalogDto.Printing(id, text(c, "name"),
                    firstNonBlank(text(c, "setName"), c.path("set").path("name").asText(null), text(c, "set")),
                    firstNonBlank(text(c, "cardNumber"), text(c, "number")), text(c, "rarity"),
                    firstNonBlank(text(c, "imageCdnUrl"), text(c, "imageCdnUrl800"), text(c, "imageUrl"),
                            "https://product-images.tcgplayer.com/fit-in/437x610/" + id + ".jpg"),
                    market.isNumber() ? market.decimalValue() : null));
        }
        return items;
    }

    /** Reads an id that may arrive as text or as a number. */
    private static String idText(JsonNode n, String field) {
        JsonNode v = n.path(field);
        if (v.isMissingNode() || v.isNull()) return null;
        String t = v.asText();
        return t == null || t.isBlank() ? null : t;
    }

    private JsonNode call(Supplier<JsonNode> request) {
        try {
            JsonNode n = guard.call(request);
            if (n == null) throw new ApiException(HttpStatus.BAD_GATEWAY, "The price provider returned nothing");
            return n;
        } catch (ApiException e) { throw e; }
        catch (RestClientResponseException e) {
            log.warn("Price provider returned HTTP {}", e.getStatusCode().value());
            if (e.getStatusCode().value() == 429) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "The price provider's daily or per-minute limit was reached. Try again later or upgrade the plan.");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Card search failed (HTTP " + e.getStatusCode().value() + "). Check PRICE_TRACKER_API_KEY.");
        } catch (Exception e) {
            log.warn("Price provider call failed: {}", e.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not reach the price provider");
        }
    }

    private Optional<BigDecimal> pick(JsonNode variants, String name, String label) {
        Iterator<String> it = variants.fieldNames();
        while (it.hasNext()) {
            String key = it.next();
            if (!key.equalsIgnoreCase(name)) continue;
            JsonNode v = variants.get(key);
            // the provider falls through to another condition when none are listed in the one asked for; reject that
            if (!label.equalsIgnoreCase(v.path("conditionUsed").asText(""))) return Optional.empty();
            JsonNode m = v.path("marketPrice");
            if (m.isNumber() && m.decimalValue().signum() > 0) return Optional.of(m.decimalValue().setScale(2, RoundingMode.HALF_UP));
        }
        return Optional.empty();
    }

    private Optional<JsonNode> fetchCard(String id, String conditionLabel) {
        try {
            JsonNode root = guard.call(() -> conditionLabel == null
                    ? http.get().uri("/cards?tcgPlayerId={id}&limit=1", id).retrieve().body(JsonNode.class)
                    : http.get().uri("/cards?tcgPlayerId={id}&condition={c}&limit=1", id, conditionLabel).retrieve().body(JsonNode.class));
            if (root == null) return Optional.empty();
            JsonNode data = root.path("data");
            JsonNode card = data.isArray() ? (data.size() > 0 ? data.get(0) : null) : (data.isObject() ? data : null);
            return Optional.ofNullable(card);
        } catch (ApiException e) {
            throw e;   // circuit open: the caller should stop, not treat it as "no price"
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 429)
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "The price provider's daily or per-minute limit was reached. Try again later or upgrade the plan.");
            log.warn("Price lookup failed for {} ({}): HTTP {}", id, conditionLabel, e.getStatusCode().value());
            return Optional.empty();
        } catch (Exception e) {
            log.warn("Price lookup failed for {} ({}): {}", id, conditionLabel, e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static String text(JsonNode n, String field) { JsonNode v = n.path(field); return v.isTextual() ? v.asText() : null; }
    private static String firstNonBlank(String... s) { for (String x : s) if (x != null && !x.isBlank()) return x; return null; }
}
