package app.services.entityServices;

import app.dao.AssignmentDAO;
import app.dao.AssignmentDelegationDAO;
import app.entities.StaffRequest;
import app.exceptions.ApiException;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;

public class StaffRequestService {
    private final EntityManagerFactory emf;
    public StaffRequestService(EntityManagerFactory emf) { this.emf = emf; }
    public record Input(StaffRequest.Type type, Long assignmentId, LocalDateTime startTime, LocalDateTime endTime, String message) {}
    public record Review(StaffRequest.Status status, Long version) {}

    public List<StaffRequest> list(Long tenantId, Long employeeId) {
        try (var em = emf.createEntityManager()) {
            var query = em.createQuery("from StaffRequest r where r.tenantId = :tenant" +
                    (employeeId == null ? "" : " and r.employeeId = :employee") + " order by r.createdAt desc", StaffRequest.class)
                    .setParameter("tenant", tenantId);
            if (employeeId != null) query.setParameter("employee", employeeId);
            return query.getResultList();
        }
    }
    public StaffRequest create(Input input, Long tenantId, Long employeeId) {
        if (input.type() == null || input.startTime() == null || input.endTime() == null || !input.endTime().isAfter(input.startTime()))
            throw new ApiException(400, "Request type and a valid start/end period are required");
        String message = input.message() == null ? "" : input.message().trim();
        if (message.length() > 1000) throw new ApiException(400, "Message must be at most 1000 characters");
        if (input.type() == StaffRequest.Type.SHIFT_CHANGE && input.assignmentId() == null)
            throw new ApiException(400, "Select the assignment you want to change");
        if (input.assignmentId() != null) {
            var assignment = new AssignmentDAO(emf).getById(input.assignmentId());
            if (assignment == null || !tenantId.equals(assignment.getTenantId()) || !assignment.isActive() ||
                    !(Objects.equals(employeeId, assignment.getAssignedEmployeeId()) ||
                      new AssignmentDelegationDAO(emf).isDelegated(assignment.getId(), employeeId)))
                throw new ApiException(404, "Assigned work not found");
        }
        try (var em = emf.createEntityManager()) {
            var request = new StaffRequest();
            request.setTenantId(tenantId); request.setEmployeeId(employeeId); request.setType(input.type());
            request.setAssignmentId(input.assignmentId()); request.setStartTime(input.startTime()); request.setEndTime(input.endTime());
            request.setMessage(message); request.setCreatedAt(Instant.now());
            em.getTransaction().begin();
            try { em.persist(request); em.getTransaction().commit(); return request; }
            catch (RuntimeException e) { if (em.getTransaction().isActive()) em.getTransaction().rollback(); throw e; }
        }
    }
    public StaffRequest review(Long id, Review review, Long tenantId, Long adminId) {
        if (review.status() == null || review.status() == StaffRequest.Status.PENDING || review.version() == null)
            throw new ApiException(400, "A decision and version are required");
        try (var em = emf.createEntityManager()) {
            em.getTransaction().begin();
            try {
                StaffRequest request = em.find(StaffRequest.class, id, LockModeType.PESSIMISTIC_WRITE);
                if (request == null || !tenantId.equals(request.getTenantId())) throw new ApiException(404, "Request not found");
                if (request.getStatus() != StaffRequest.Status.PENDING || request.getVersion() != review.version())
                    throw new ApiException(409, "This request has already changed. Refresh and try again.");
                request.setStatus(review.status()); request.setReviewedBy(adminId); request.setReviewedAt(Instant.now());
                em.getTransaction().commit(); return request;
            } catch (RuntimeException e) { if (em.getTransaction().isActive()) em.getTransaction().rollback(); throw e; }
        }
    }
}
