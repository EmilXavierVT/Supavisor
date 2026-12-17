package app.services.entityServices;

import app.entities.*;
import app.exceptions.ApiException;
import jakarta.persistence.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class ShiftNotificationService {
    private final EntityManagerFactory emf;
    public ShiftNotificationService(EntityManagerFactory emf) { this.emf = emf; }
    public record Inbox(List<ShiftNotification> items, long unreadCount) {}
    public record ReadAll(Long throughId) {}
    public record Snapshot(String name, String address, String notes, LocalDateTime start, LocalDateTime end,
                           Integer minutes, Long responsible, boolean active, boolean cancelled, Long venue, List<Long> products, List<String> resources) {}
    public static Snapshot snapshot(Assignment a) {
        return new Snapshot(a.getName(), a.getAddress(), a.getNotes(), a.getStartTime(), a.getEstimatedEndTime(),
                a.getEstimatedMinutes(), a.getAssignedEmployeeId(), a.isActive(), a.getState() == AssignmentState.CANCELLED, a.getVenue() == null ? null : a.getVenue().getId(),
                List.copyOf(a.getProductIds()), a.getResourceRequirements().stream().map(r -> r.getProductId() + ":" + r.getMode()).toList());
    }
    // Called inside the assignment transaction: failed updates cannot deliver notifications.
    public static void recordUpdate(EntityManager em, Snapshot before, Assignment updated) {
        Snapshot after = snapshot(updated);
        if (before.equals(after)) return;
        Set<Long> recipients = new HashSet<>(em.createQuery("select d.employee.id from AssignmentDelegation d where d.assignment.id = :id", Long.class)
                .setParameter("id", updated.getId()).getResultList());
        recipients.add(before.responsible()); recipients.add(after.responsible()); recipients.remove(null);
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(before.start(), after.start()) || !Objects.equals(before.end(), after.end()) || !Objects.equals(before.minutes(), after.minutes())) changes.add("time");
        if (!Objects.equals(before.address(), after.address()) || !Objects.equals(before.venue(), after.venue())) changes.add("location");
        if (!Objects.equals(before.notes(), after.notes())) changes.add("notes");
        if (!Objects.equals(before.name(), after.name())) changes.add("name");
        if (!Objects.equals(before.responsible(), after.responsible())) changes.add("responsible person");
        if (before.cancelled() != after.cancelled()) changes.add(after.cancelled() ? "cancelled" : "cancellation reversed");
        if (before.active() != after.active()) changes.add(after.active() ? "reactivated" : "deactivated");
        if (!before.products().equals(after.products()) || !before.resources().equals(after.resources())) changes.add("resources");
        String message = "Shift updated: " + String.join(", ", changes) + ".";
        if (after.start() != null) message += " Starts " + after.start().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.ENGLISH)) + ".";
        for (Long userId : recipients) {
            boolean newlyResponsible = userId.equals(after.responsible()) && !Objects.equals(before.responsible(), after.responsible());
            record(em, updated, userId, newlyResponsible ? "You are now responsible for this assignment. " + message : message);
        }
    }
    public static void record(EntityManager em, Assignment assignment, Long userId, String message) {
        if (userId == null) return;
        User user = em.find(User.class, userId);
        if (user == null || !user.getIsActive() || !Objects.equals(user.getTenantId(), assignment.getTenantId())) return;
        ShiftNotification notification = new ShiftNotification();
        notification.setTenantId(assignment.getTenantId()); notification.setUserId(userId);
        notification.setAssignmentId(assignment.getId()); notification.setAssignmentName(assignment.getName());
        notification.setMessage(message); notification.setCreatedAt(Instant.now());
        em.persist(notification);
        app.services.push.PushSubscriptions.enqueue(em, notification);
    }
    public Inbox list(Long tenantId, Long userId) {
        try (var em = emf.createEntityManager()) {
            var items = em.createQuery("from ShiftNotification n where n.tenantId = :tenant and n.userId = :user and n.clearedAt is null order by n.id desc", ShiftNotification.class)
                    .setParameter("tenant", tenantId).setParameter("user", userId).setMaxResults(100).getResultList();
            long unread = em.createQuery("select count(n) from ShiftNotification n where n.tenantId = :tenant and n.userId = :user and n.clearedAt is null and n.readAt is null", Long.class)
                    .setParameter("tenant", tenantId).setParameter("user", userId).getSingleResult();
            return new Inbox(items, unread);
        }
    }
    public void clear(Long throughId, Long tenantId, Long userId) {
        if (throughId == null || throughId < 1) throw new ApiException(400, "throughId is required");
        try (var em = emf.createEntityManager()) {
            em.getTransaction().begin();
            try {
                em.createQuery("update ShiftNotification n set n.clearedAt = :now where n.tenantId = :tenant and n.userId = :user and n.clearedAt is null and n.id <= :id")
                        .setParameter("now", Instant.now()).setParameter("tenant", tenantId).setParameter("user", userId).setParameter("id", throughId).executeUpdate();
                em.getTransaction().commit();
            } catch (RuntimeException e) { if (em.getTransaction().isActive()) em.getTransaction().rollback(); throw e; }
        }
    }
    public void markRead(Long id, Long throughId, Long tenantId, Long userId) {
        if (id == null && (throughId == null || throughId < 1)) throw new ApiException(400, "throughId is required");
        try (var em = emf.createEntityManager()) {
            em.getTransaction().begin();
            try {
                if (id != null) {
                    var n = em.find(ShiftNotification.class, id);
                    if (n == null || !tenantId.equals(n.getTenantId()) || !userId.equals(n.getUserId())) throw new ApiException(404, "Notification not found");
                }
                em.createQuery("update ShiftNotification n set n.readAt = :now where n.tenantId = :tenant and n.userId = :user and n.clearedAt is null and n.readAt is null and n.id " + (id == null ? "<= :id" : "= :id"))
                        .setParameter("now", Instant.now()).setParameter("tenant", tenantId).setParameter("user", userId).setParameter("id", id == null ? throughId : id).executeUpdate();
                em.getTransaction().commit();
            } catch (RuntimeException e) { if (em.getTransaction().isActive()) em.getTransaction().rollback(); throw e; }
        }
    }
}
