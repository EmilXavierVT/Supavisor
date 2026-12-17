package app.services.push;

import app.entities.*;
import nl.martijndwars.webpush.Utils;
import org.bouncycastle.jce.interfaces.*;
import org.junit.jupiter.api.Test;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.*;

class WebPushTransportTest {
    @Test void preparesEncryptedPayloadWithSignedVapidAndBoundedTimeout() throws Exception {
        WebPushTransport.registerProvider();
        var generator = KeyPairGenerator.getInstance("ECDH", "BC"); generator.initialize(new ECGenParameterSpec("secp256r1"));
        var server = generator.generateKeyPair(); var browser = generator.generateKeyPair(); var enc = Base64.getUrlEncoder().withoutPadding();
        String publicKey = enc.encodeToString(Utils.encode((ECPublicKey) server.getPublic()));
        String privateKey = enc.encodeToString(Utils.encode((ECPrivateKey) server.getPrivate()));
        var transport = new WebPushTransport(publicKey, privateKey, "https://supavisor.project-ice.dk");
        var subscription = new BrowserPushSubscription(); subscription.setEndpoint("https://fcm.googleapis.com/fcm/send/test");
        subscription.setP256dh(enc.encodeToString(Utils.encode((ECPublicKey) browser.getPublic()))); subscription.setAuth(enc.encodeToString(new byte[16]));
        var n = new ShiftNotification(); n.setId(42L); n.setAssignmentId(7L); n.setAssignmentName("Test shift"); n.setMessage("You are now responsible for this assignment.");
        var request = transport.prepare(subscription, n);
        assertEquals("aes128gcm", request.headers().firstValue("Content-Encoding").orElseThrow());
        assertEquals("86400", request.headers().firstValue("TTL").orElseThrow());
        assertTrue(request.bodyPublisher().orElseThrow().contentLength() > 100);
        assertEquals(10, request.timeout().orElseThrow().toSeconds());
        String authorization = request.headers().firstValue("Authorization").orElseThrow();
        assertTrue(authorization.startsWith("vapid t="));
        String jwt = authorization.substring(8, authorization.indexOf(", k="));
        var jws = new org.jose4j.jws.JsonWebSignature(); jws.setCompactSerialization(jwt); jws.setKey(server.getPublic());
        assertTrue(jws.verifySignature()); assertTrue(jws.getPayload().contains("https://fcm.googleapis.com"));
        assertTrue(authorization.endsWith(publicKey));
    }
}
