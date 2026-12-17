package app.services.push;

import app.entities.*;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.concurrent.*;
import org.slf4j.LoggerFactory;

public final class PushDeliveryJob implements AutoCloseable {
    @FunctionalInterface public interface Sender { int send(BrowserPushSubscription subscription, ShiftNotification notification) throws Exception; }
    private final EntityManagerFactory emf;
    private final Sender sender;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "web-push-delivery"); t.setDaemon(true); return t; });
    public PushDeliveryJob(EntityManagerFactory emf, Sender sender) { this.emf = emf; this.sender = sender; }
    public void start() { executor.scheduleWithFixedDelay(() -> {
        try { deliverPending(); }
        catch (RuntimeException e) { LoggerFactory.getLogger(PushDeliveryJob.class).warn("Push delivery cycle failed; queued messages will be retried"); }
    }, 0, 5, TimeUnit.SECONDS); }
    public void deliverPending() {
        java.util.List<Long> ids;
        try (var em = emf.createEntityManager()) {
            ids = em.createQuery("select d.id from PushDelivery d where d.completedAt is null and d.nextAttemptAt <= :now order by d.id", Long.class)
                    .setParameter("now", Instant.now()).setMaxResults(25).getResultList();
        }
        for (Long id : ids) deliver(id);
    }
    private void deliver(Long id) {
        try (var em = emf.createEntityManager()) {
            em.getTransaction().begin();
            try {
                // Lock across delivery to prevent competing workers from sending the same queue item.
                PushDelivery d = em.find(PushDelivery.class, id, LockModeType.PESSIMISTIC_WRITE);
                Instant now = Instant.now();
                if (d == null || d.getCompletedAt() != null || d.getNextAttemptAt().isAfter(now)) { em.getTransaction().commit(); return; }
                var sub = d.getSubscription(); var n = d.getNotification();
                User user = em.find(User.class, sub.getUserId());
                if (n.getClearedAt() != null || user == null || !user.getIsActive() || !sub.getTenantId().equals(user.getTenantId())
                        || !sub.getUserId().equals(n.getUserId()) || !sub.getTenantId().equals(n.getTenantId())
                        || n.getCreatedAt().isBefore(now.minusSeconds(86400))) {
                    d.setCompletedAt(now); em.getTransaction().commit(); return;
                }
                int status;
                try { status = sender.send(sub, n); }
                catch (Exception e) { status = 0; if (e instanceof InterruptedException) Thread.currentThread().interrupt(); }
                d.setAttempts(d.getAttempts() + 1);
                if (status == 404 || status == 410) {
                    PushSubscriptions.delete(em, sub);
                } else if (status >= 200 && status < 300) {
                    d.setCompletedAt(now);
                } else if (d.getAttempts() >= 8 || (status >= 400 && status < 500 && status != 429 && status != 401 && status != 403)) {
                    d.setCompletedAt(now);
                    LoggerFactory.getLogger(PushDeliveryJob.class).warn("Push delivery {} stopped after {} attempts (status {})", id, d.getAttempts(), status);
                } else {
                    d.setNextAttemptAt(now.plusSeconds(Math.min(3600, 30L << (d.getAttempts() - 1))));
                }
                em.getTransaction().commit();
            } catch (RuntimeException e) { if (em.getTransaction().isActive()) em.getTransaction().rollback(); throw e; }
        }
    }
    @Override public void close() { executor.shutdownNow(); }
}
