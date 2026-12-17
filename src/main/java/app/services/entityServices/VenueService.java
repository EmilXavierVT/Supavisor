package app.services.entityServices;

import app.entities.Venue;
import app.exceptions.ApiException;
import jakarta.persistence.*;
import java.util.List;

public class VenueService {
    private final EntityManagerFactory emf;
    private final app.services.address.AddressVerification addresses;
    public VenueService(EntityManagerFactory emf) { this(emf, app.services.address.AddressRegistry.fromEnvironment()); }
    public VenueService(EntityManagerFactory emf, app.services.address.AddressRegistry registry) {
        this.emf = emf;
        this.addresses = new app.services.address.AddressVerification(registry);
    }
    public record Input(String name, String address, String notes, Boolean active, String addressId) {}

    public List<Venue> list(Long tenantId) {
        try (var em = emf.createEntityManager()) {
            return em.createQuery("from Venue v where v.tenantId = :tenant order by lower(v.name)", Venue.class)
                    .setParameter("tenant", tenantId).getResultList();
        }
    }
    public Venue find(Long id, Long tenantId) {
        try (var em = emf.createEntityManager()) { return find(em, id, tenantId); }
    }
    private Venue find(EntityManager em, Long id, Long tenantId) {
        Venue venue = id == null ? null : em.find(Venue.class, id);
        if (venue == null || !tenantId.equals(venue.getTenantId())) throw new ApiException(404, "Venue not found");
        return venue;
    }
    public Venue save(Long id, Input input, Long tenantId) {
        String name = required(input.name(), "Name", 255);
        String address = required(input.address(), "Address", 255);
        Venue previous = id == null ? null : find(id, tenantId);
        var verified = addresses.resolve(input.addressId(), address, previous == null ? null : previous.getAddressId(), previous == null ? null : previous.getAddress());
        String notes = input.notes() == null ? null : input.notes().trim();
        if (notes != null && notes.length() > 1000) throw new ApiException(400, "Notes must be at most 1000 characters");
        try (var em = emf.createEntityManager()) {
            em.getTransaction().begin();
            try {
                Venue venue = id == null ? new Venue() : find(em, id, tenantId);
                boolean duplicate = em.createQuery("from Venue v where v.tenantId = :tenant and lower(v.name) = :name", Venue.class)
                        .setParameter("tenant", tenantId).setParameter("name", name.toLowerCase(java.util.Locale.ROOT))
                        .getResultStream().anyMatch(v -> !v.getId().equals(id));
                if (duplicate) throw new ApiException(409, "A venue with this name already exists");
                venue.setTenantId(tenantId); venue.setName(name); venue.setAddress(verified.label()); venue.setAddressId(verified.id()); venue.setNotes(notes);
                if (input.active() != null) venue.setActive(input.active());
                if (id == null) em.persist(venue);
                em.getTransaction().commit();
                return venue;
            } catch (RuntimeException e) {
                if (em.getTransaction().isActive()) em.getTransaction().rollback();
                throw e;
            }
        }
    }
    private String required(String value, String label, int limit) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty() || text.length() > limit) throw new ApiException(400, label + " is required and must be at most " + limit + " characters");
        return text;
    }
}
