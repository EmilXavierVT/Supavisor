package app.support;

import app.services.address.AddressRegistry;
import com.sun.net.httpserver.HttpServer;
import java.net.URI;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** A local HTTP fixture for the external address registry only. */
public final class AddressRegistryStub implements AutoCloseable {
    public static final String ID = "197b47fd-050a-40cb-85a9-11418e009374";
    public static final String LABEL = "Nr. Bjertvej 87A, Nr Bjert, 6000 Kolding";
    private final HttpServer server;
    private record Response(int status, String body) {}
    private volatile Response override;
    public AddressRegistryStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/adresser/", exchange -> {
                Response response = override;
                if (response == null) {
                    if (exchange.getRequestURI().getPath().equals("/adresser/soeg")) {
                        boolean street = exchange.getRequestURI().getRawQuery().contains("Sortemosevej");
                        response = new Response(200, "{\"status\":\"ok\",\"fund\":[{\"id\":\"" + ID + "\",\"titel\":\"" + LABEL + "\",\"type\":\"" + (street ? "navngivenvejpostnummer" : "adresse") + "\"}]}");
                    } else if (exchange.getRequestURI().getPath().equals("/adresser/" + ID)) {
                        response = new Response(200, addressJson());
                    } else response = new Response(404, "{}");
                }
                byte[] bytes = response.body().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(response.status(), bytes.length);
                try (var out = exchange.getResponseBody()) { out.write(bytes); }
            });
            server.start();
        } catch (java.io.IOException e) { throw new RuntimeException(e); }
    }
    public static String addressJson() {
        return """
                {"status":"ok","adresse":{"id_lokalid":"%s","adressebetegnelse":"%s",
                "status":"3","virkningtil":null,"registreringtil":null,
                "husnummer":{"status":"3","virkningtil":null,"registreringtil":null,
                "vejnavn":"Nr. Bjertvej","husnummertekst":"87A",
                "postnummer":{"postnr":"6000","navn":"Kolding"}}}}
                """.formatted(ID, LABEL);
    }
    public void respondWith(int status, String body) { override = new Response(status, body); }
    public AddressRegistry client() {
        return new AddressRegistry(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"), "test-only-token", Duration.ofSeconds(2));
    }
    @Override public void close() { server.stop(0); }
}
