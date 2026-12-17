package app.services.address;

import app.exceptions.ApiException;
import app.support.AddressRegistryStub;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class AddressRegistryTest {
    private AddressRegistryStub stub;
    private AddressRegistry registry;
    @BeforeEach void setUp() { stub = new AddressRegistryStub(); registry = stub.client(); }
    @AfterEach void close() { stub.close(); }
    @Test void distinguishesStreetSuggestionsFromConcreteAddresses() {
        assertFalse(registry.search("Sortemosevej").get(0).selectable());
        assertTrue(registry.search("Nr Bjertvej 87A").get(0).selectable());
        assertEquals(AddressRegistryStub.LABEL, registry.verifyId(AddressRegistryStub.ID));
    }
    @Test void rejectsInvalidAndUnknownIds() {
        assertEquals(400, assertThrows(ApiException.class, () -> registry.verifyId("not-an-id")).getCode());
        assertEquals(400, assertThrows(ApiException.class, () -> registry.verifyId("00000000-0000-0000-0000-000000000000")).getCode());
    }
    @Test void rejectsHistoricalAndIncompleteAddresses() {
        stub.respondWith(200, AddressRegistryStub.addressJson().replace("\"status\":\"3\"", "\"status\":\"4\""));
        assertEquals(400, assertThrows(ApiException.class, () -> registry.verifyId(AddressRegistryStub.ID)).getCode());
        stub.respondWith(200, AddressRegistryStub.addressJson().replace("\"husnummertekst\":\"87A\"", "\"husnummertekst\":\"\""));
        assertEquals(400, assertThrows(ApiException.class, () -> registry.verifyId(AddressRegistryStub.ID)).getCode());
    }
    @Test void registryOutagesAndMalformedDataNeverVerify() {
        stub.respondWith(503, "down");
        assertEquals(503, assertThrows(ApiException.class, () -> registry.verifyId(AddressRegistryStub.ID)).getCode());
        stub.respondWith(200, "{}");
        assertEquals(503, assertThrows(ApiException.class, () -> registry.search("Kolding")).getCode());
    }
    @Test void enforcesSearchLength() {
        assertTrue(registry.search("ab").isEmpty());
        assertEquals(400, assertThrows(ApiException.class, () -> registry.search("x".repeat(74))).getCode());
    }
    @Test void canonicalRegistryLabelOverridesUserSuppliedText() {
        var result = new AddressVerification(registry).resolve(AddressRegistryStub.ID, "invented", null, null);
        assertEquals(AddressRegistryStub.ID, result.id());
        assertEquals(AddressRegistryStub.LABEL, result.label());
    }
    @Test void unchangedSavedAddressDoesNotDependOnRegistryAvailability() {
        stub.respondWith(503, "down");
        var result = new AddressVerification(registry).resolve(AddressRegistryStub.ID, AddressRegistryStub.LABEL, AddressRegistryStub.ID, AddressRegistryStub.LABEL);
        assertEquals(AddressRegistryStub.ID, result.id());
        assertThrows(ApiException.class, () -> new AddressVerification(registry).resolve(AddressRegistryStub.ID, "changed", AddressRegistryStub.ID, AddressRegistryStub.LABEL));
    }
    @Test void legacyFreeTextIsNeverMarkedVerified() {
        var result = new AddressVerification(registry).resolve(null, "Legacy address", AddressRegistryStub.ID, "Old address");
        assertNull(result.id());
        assertEquals("Legacy address", result.label());
    }
}
