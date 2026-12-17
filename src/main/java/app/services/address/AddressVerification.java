package app.services.address;

import java.util.Objects;

public final class AddressVerification {
    private final AddressRegistry registry;
    public record Address(String id, String label) {}
    public AddressVerification(AddressRegistry registry) { this.registry = registry; }
    public Address resolve(String id, String label, String previousId, String previousLabel) {
        String normalizedId = id == null || id.isBlank() ? null : id.strip();
        if (normalizedId == null) return new Address(null, label);
        if (Objects.equals(normalizedId, previousId) && Objects.equals(label, previousLabel))
            return new Address(previousId, previousLabel);
        return new Address(normalizedId, registry.verifyId(normalizedId));
    }
}
