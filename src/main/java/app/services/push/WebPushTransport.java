package app.services.push;

import app.entities.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.Encoding;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import java.net.URI;
import java.net.http.*;
import java.security.Security;
import java.time.Duration;
import java.util.Map;

public class WebPushTransport implements PushDeliveryJob.Sender {
    private final PushService service;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    public static void registerProvider() { if (Security.getProvider("BC") == null) Security.addProvider(new BouncyCastleProvider()); }
    public static String publicKey() { return System.getenv().getOrDefault("WEB_PUSH_PUBLIC_KEY", ""); }
    public static boolean configured() { return !publicKey().isBlank() && !System.getenv().getOrDefault("WEB_PUSH_PRIVATE_KEY", "").isBlank(); }
    public WebPushTransport() throws Exception {
        this(publicKey(), System.getenv("WEB_PUSH_PRIVATE_KEY"), System.getenv().getOrDefault("WEB_PUSH_SUBJECT", "https://supavisor.project-ice.dk"));
    }
    public WebPushTransport(String publicKey, String privateKey, String subject) throws Exception {
        registerProvider();
        service = new PushService(publicKey, privateKey, subject);
        if (!nl.martijndwars.webpush.Utils.verifyKeyPair(service.getPrivateKey(), service.getPublicKey())) throw new IllegalArgumentException("Web Push key mismatch");
    }
    @Override public int send(BrowserPushSubscription subscription, ShiftNotification notification) throws Exception {
        return client.send(prepare(subscription, notification), HttpResponse.BodyHandlers.discarding()).statusCode();
    }
    public HttpRequest prepare(BrowserPushSubscription subscription, ShiftNotification notification) throws Exception {
        PushSubscriptions.validateEndpoint(subscription.getEndpoint());
        byte[] payload = new ObjectMapper().writeValueAsBytes(Map.of("title", "Supavisor · " + notification.getAssignmentName(),
                "body", notification.getMessage(), "tag", "shift-notification-" + notification.getId(),
                "url", "/employee?assignment=" + notification.getAssignmentId()));
        var prepared = service.preparePost(new Notification(subscription.getEndpoint(), subscription.getP256dh(), subscription.getAuth(), payload, 86400), Encoding.AES128GCM);
        var builder = HttpRequest.newBuilder(URI.create(subscription.getEndpoint())).timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofByteArray(prepared.getEntity().getContent().readAllBytes()));
        for (var header : prepared.getAllHeaders()) builder.header(header.getName(), header.getValue());
        return builder.build();
    }
}
