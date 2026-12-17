package app.services.address;

import app.exceptions.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.List;
import java.util.Set;
import java.util.stream.StreamSupport;

/** Resolves addresses against KDS' current DAR address service. */
public final class AddressRegistry {
    public record Suggestion(UUID id, String label, boolean selectable) {}
    private static final Set<String> RESULT_TYPES = Set.of("adresse", "husnummer", "navngivenvejpostnummer", "navngivenvej", "vejnavn", "vejnavnhusnummer");
    private final URI base;
    private final String token;
    private final Duration timeout;
    private final HttpClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    public AddressRegistry(URI base, String token, Duration timeout) {
        this.base = base;
        this.token = token;
        this.timeout = timeout;
        this.client = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    public static AddressRegistry fromEnvironment() {
        String configured = System.getenv("SUPAVISOR_ADDRESS_TOKEN");
        return new AddressRegistry(URI.create("https://adressevaelger.dk/"),
                configured == null || configured.isBlank() ? "adressevaelger123" : configured,
                Duration.ofSeconds(4));
    }

    public List<Suggestion> search(String query) {
        String text = query == null ? "" : query.strip();
        if (text.length() < 3) return List.of();
        if (text.length() > 73) throw new ApiException(400, "Search must contain at most 73 characters.");
        JsonNode response = get("adresser/soeg?tekst=" + encode(text) + "&maksimum=10&medtagforeloebige=false");
        requireSuccess(response);
        if (!response.path("fund").isArray()) throw unavailable();
        return StreamSupport.stream(response.path("fund").spliterator(), false)
                .filter(result -> RESULT_TYPES.contains(result.path("type").asText()))
                .limit(10).map(AddressRegistry::suggestion).toList();
    }

    private static Suggestion suggestion(JsonNode result) {
        UUID id;
        String label = result.path("titel").asText();
        try {
            id = parseId(result.path("id").asText());
        } catch (ApiException e) {
            throw unavailable();
        }
        if (label.isBlank() || label.length() > 255) throw unavailable();
        return new Suggestion(id, label, "adresse".equals(result.path("type").asText()));
    }

    public String verifyId(String id) {
        UUID addressId = parseId(id);
        JsonNode response = get("adresser/" + addressId + "?");
        requireSuccess(response);
        JsonNode canonical = response.path("adresse");
        if (!deliverable(addressId, canonical)) throw invalid();
        String label = canonical.path("adressebetegnelse").asText();
        if (label.isBlank() || label.length() > 255) throw unavailable();
        return label;
    }

    private static void requireSuccess(JsonNode response) {
        if (!"ok".equals(response.path("status").asText())) throw unavailable();
    }

    private static boolean deliverable(UUID id, JsonNode address) {
        JsonNode house = address.path("husnummer");
        return id.toString().equalsIgnoreCase(address.path("id_lokalid").asText())
                && current(address) && current(house) && concrete(house);
    }

    private static boolean current(JsonNode node) {
        return node.path("status").asInt() == 3 && node.path("virkningtil").isNull()
                && node.path("registreringtil").isNull();
    }

    private static boolean concrete(JsonNode house) {
        return !house.path("vejnavn").asText().isBlank() && !house.path("husnummertekst").asText().isBlank()
                && house.at("/postnummer/postnr").asText().matches("[0-9]{4}")
                && !house.at("/postnummer/navn").asText().isBlank();
    }

    private static UUID parseId(String value) {
        if (value == null) throw invalid();
        try {
            UUID id = UUID.fromString(value);
            if (!id.toString().equalsIgnoreCase(value)) throw invalid();
            return id;
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    private JsonNode get(String path) {
        try {
            JsonNode json = mapper.readTree(readBody(path));
            if (json == null || !json.isObject()) throw unavailable();
            return json;
        } catch (IOException e) {
            throw unavailable();
        }
    }

    private String readBody(String path) {
        HttpRequest request = HttpRequest.newBuilder(base.resolve(path + "&token=" + encode(token)))
                .timeout(timeout).header("Accept", "application/json").GET().build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) throw invalid();
            if (response.statusCode() != 200) throw unavailable();
            return response.body();
        } catch (IOException e) {
            throw unavailable();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private static ApiException invalid() {
        return new ApiException(400, "Choose an existing address with a house number.");
    }

    private static ApiException unavailable() {
        return new ApiException(503, "The address registry is unavailable. Please try again.");
    }
}
