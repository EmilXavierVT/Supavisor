package app.services.push;

import app.entities.*;
import app.exceptions.ApiException;
import jakarta.persistence.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

public class PushSubscriptions {
    private final EntityManagerFactory emf;
    public PushSubscriptions(EntityManagerFactory emf) { this.emf = emf; }
    public record Keys(String p256dh, String auth) {}
    public record Input(String endpoint, Keys keys) {}
    public record Endpoint(String endpoint) {}

    // Browser endpoints are bearer capabilities. Restrict outbound hosts and never follow redirects.
    public static void validateEndpoint(String endpoint) {
        try {
            if (endpoint == null || endpoint.length() > 2048) throw new IllegalArgumentException();
            URI uri = URI.create(endpoint);
            String host = Objects.requireNonNull(uri.getHost()).toLowerCase(Locale.ROOT);
            boolean allowed = host.equals("fcm.googleapis.com") || host.equals("updates.push.services.mozilla.com")
                    || host.endsWith(".push.apple.com") || host.equals("web.push.apple.com")
                    || host.endsWith(".notify.windows.com");
            if (!allowed || !"https".equals(uri.getScheme()) || (uri.getPort() != -1 && uri.getPort() != 443)
                    || uri.getRawUserInfo() != null || uri.getFragment() != null || uri.getPath().length() < 2) throw new IllegalArgumentException();
        } catch (RuntimeException e) { throw new ApiException(400, "Unsupported browser push endpoint"); }
    }
    private static String hash(String endpoint) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(endpoint.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    public void save(Input input, Long tenantId, Long userId) {
        if (input == null) throw new ApiException(400, "Subscription is required");
        validateEndpoint(input.endpoint());
        try {
            byte[] key = Base64.getUrlDecoder().decode(input.keys().p256dh());
            byte[] auth = Base64.getUrlDecoder().decode(input.keys().auth());
            if (key.length != 65 || key[0] != 4 || auth.length != 16) throw new IllegalArgumentException();
            WebPushTransport.registerProvider();
            nl.martijndwars.webpush.Utils.loadPublicKey(input.keys().p256dh());
        } catch (Exception e) { throw new ApiException(400, "Invalid browser push keys"); }
        try (var em = emf.createEntityManager()) {
            em.getTransaction().begin();
            try {
                User owner = em.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
                if (owner == null || !owner.getIsActive() || !tenantId.equals(owner.getTenantId())) throw new ApiException(403, "Active account required");
                var existing = em.createQuery("from BrowserPushSubscription where endpointHash = :hash", BrowserPushSubscription.class)
                        .setParameter("hash", hash(input.endpoint())).getResultStream().findFirst().orElse(null);
                if (existing != null && (!userId.equals(existing.getUserId()) || !tenantId.equals(existing.getTenantId())))
                    throw new ApiException(409, "This browser subscription belongs to another account. Disable it and enable push again.");
                if (existing == null) {
                    long count = em.createQuery("select count(s) from BrowserPushSubscription s where s.userId = :user", Long.class).setParameter("user", userId).getSingleResult();
                    if (count >= 20) throw new ApiException(409, "Device limit reached. Disable push on an unused device first.");
                    existing = new BrowserPushSubscription(); existing.setTenantId(tenantId); existing.setUserId(userId);
                    existing.setCreatedAt(Instant.now()); existing.setEndpoint(input.endpoint()); existing.setEndpointHash(hash(input.endpoint()));
                }
                existing.setP256dh(input.keys().p256dh()); existing.setAuth(input.keys().auth());
                em.persist(existing); em.getTransaction().commit();
            } catch (RuntimeException e) { if (em.getTransaction().isActive()) em.getTransaction().rollback(); throw e; }
        }
    }
    public void remove(String endpoint, Long tenantId, Long userId) {
        validateEndpoint(endpoint);
        try (var em = emf.createEntityManager()) {
            em.getTransaction().begin();
            try {
                var subscriptions = em.createQuery("from BrowserPushSubscription where endpointHash = :hash and tenantId = :tenant and userId = :user", BrowserPushSubscription.class)
                        .setParameter("hash", hash(endpoint)).setParameter("tenant", tenantId).setParameter("user", userId).getResultList();
                for (var subscription : subscriptions) delete(em, subscription);
                em.getTransaction().commit();
            } catch (RuntimeException e) { if (em.getTransaction().isActive()) em.getTransaction().rollback(); throw e; }
        }
    }
    public static void delete(EntityManager em, BrowserPushSubscription subscription) {
        em.createQuery("delete from PushDelivery where subscription.id = :id").setParameter("id", subscription.getId()).executeUpdate();
        em.createQuery("delete from BrowserPushSubscription where id = :id").setParameter("id", subscription.getId()).executeUpdate();
        // Bulk deletes bypass the persistence context; discard managed deliveries referencing the deleted device.
        em.clear();
    }
    public static void enqueue(EntityManager em, ShiftNotification notification) {
        var subscriptions = em.createQuery("from BrowserPushSubscription where tenantId = :tenant and userId = :user", BrowserPushSubscription.class)
                .setParameter("tenant", notification.getTenantId()).setParameter("user", notification.getUserId()).getResultList();
        for (var subscription : subscriptions) {
            PushDelivery delivery = new PushDelivery(); delivery.setNotification(notification); delivery.setSubscription(subscription);
            delivery.setNextAttemptAt(Instant.now()); em.persist(delivery);
        }
    }
}
