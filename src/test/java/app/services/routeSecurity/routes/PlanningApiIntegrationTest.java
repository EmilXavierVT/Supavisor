package app.services.routeSecurity.routes;

import app.config.ApplicationConfig;
import app.support.AddressRegistryStub;
import app.config.TestEntityManagerFactory;
import app.dao.UserDAO;
import app.entities.Assignment;
import app.entities.AssignmentState;
import app.entities.Tenant;
import app.entities.User;
import app.services.routeSecurity.RoutePackage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.Javalin;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers
class PlanningApiIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("supavisor_planning_test")
            .withUsername("test")
            .withPassword("test");

    private static final String PASSWORD = "secret-password";

    private static EntityManagerFactory emf;
    private static ApplicationConfig applicationConfig;
    private static Javalin app;
    private static HttpClient httpClient;
    private static ObjectMapper objectMapper;
    private static UserDAO userDAO;

    @BeforeAll
    static void setUp() {
        emf = TestEntityManagerFactory.create(POSTGRES);
        RoutePackage routes = new RoutePackage(emf);
        applicationConfig = new ApplicationConfig(emf);
        app = applicationConfig
                .cors()
                .apiExceptions()
                .exceptions()
                .notFound()
                .security()
                .route(routes.getRoutes())
                .start(0);
        httpClient = HttpClient.newHttpClient();
        objectMapper = new ObjectMapper();
        userDAO = new UserDAO(emf);
    }

    @AfterAll
    static void tearDown() {
        if (applicationConfig != null) {
            applicationConfig.stopServer();
        }
        if (emf != null) {
            emf.close();
        }
    }

    @Test
    void venuesAreTenantScopedAndOnlyAdminsCanWrite() throws Exception {
        Tenant tenant = createTenant();
        String admin = tokenFor("ADMIN", tenant.getId());
        String employee = tokenFor("USER", tenant.getId());
        String otherAdmin = tokenFor("ADMIN", createTenant().getId());
        String body = "{\"name\":\"Main hall\",\"address\":\"Harbour 1\"}";
        assertEquals(403, send("POST", "/api/venue/", employee, body).statusCode());
        var created = send("POST", "/api/venue/", admin, body);
        assertEquals(201, created.statusCode(), created.body());
        long id = json(created).get("id").asLong();
        assertEquals(1, json(send("GET", "/api/venue/all", employee, null)).size());
        assertEquals(0, json(send("GET", "/api/venue/all", otherAdmin, null)).size());
        assertEquals(404, send("PUT", "/api/venue/" + id, otherAdmin, body).statusCode());
        assertEquals(409, send("POST", "/api/venue/", admin, body).statusCode());
    }

    @Test
    void assignmentPersistsVenueAndRejectsCrossTenantVenue() throws Exception {
        Tenant tenant = createTenant();
        String admin = tokenFor("ADMIN", tenant.getId());
        String otherAdmin = tokenFor("ADMIN", createTenant().getId());
        var venue = send("POST", "/api/venue/", admin, "{\"name\":\"Hall\",\"address\":\"Harbour 1\"}");
        long venueId = json(venue).get("id").asLong();
        String body = "{\"name\":\"Dinner\",\"venueId\":" + venueId + "}";
        assertEquals(404, send("POST", "/api/assignment/", otherAdmin, body).statusCode());
        var created = send("POST", "/api/assignment/", admin, body);
        assertEquals(201, created.statusCode(), created.body());
        assertEquals("Hall", json(created).get("venueName").asText());
        assertEquals("Harbour 1", json(created).get("address").asText());
        long id = json(created).get("id").asLong();
        var updated = send("PUT", "/api/assignment/" + id, admin,
                "{\"name\":\"Dinner\",\"version\":" + json(created).get("version") + ",\"venueId\":null}");
        assertEquals(200, updated.statusCode(), updated.body());
        assertTrue(json(updated).get("venueId").isNull());
    }

    @Test
    void requestsPersistAndArePrivateWithAdminReview() throws Exception {
        Tenant tenant = createTenant();
        String admin = tokenFor("ADMIN", tenant.getId());
        String employee = tokenFor("USER", tenant.getId());
        String colleague = tokenFor("USER", tenant.getId());
        String otherAdmin = tokenFor("ADMIN", createTenant().getId());
        String body = "{\"type\":\"TIME_OFF\",\"startTime\":\"2027-01-03T09:00:00\",\"endTime\":\"2027-01-04T17:00:00\",\"message\":\"Family event\",\"employeeId\":999,\"tenantId\":999,\"status\":\"APPROVED\"}";
        assertEquals(400, send("POST", "/api/staff-request/", employee, body).statusCode());
        body = "{\"type\":\"TIME_OFF\",\"startTime\":\"2027-01-03T09:00:00\",\"endTime\":\"2027-01-04T17:00:00\",\"message\":\"Family event\"}";
        var created = send("POST", "/api/staff-request/", employee, body);
        assertEquals(201, created.statusCode(), created.body());
        long id = json(created).get("id").asLong();
        assertEquals("PENDING", json(created).get("status").asText());
        assertEquals(tenant.getId().longValue(), json(created).get("tenantId").asLong());
        assertEquals(1, json(send("GET", "/api/staff-request/", employee, null)).size());
        assertEquals(0, json(send("GET", "/api/staff-request/", colleague, null)).size());
        assertEquals(0, json(send("GET", "/api/staff-request/", otherAdmin, null)).size());
        assertEquals(1, json(send("GET", "/api/staff-request/", admin, null)).size());
        String review = "{\"status\":\"APPROVED\",\"version\":0}";
        assertEquals(403, send("PUT", "/api/staff-request/" + id, employee, review).statusCode());
        assertEquals(404, send("PUT", "/api/staff-request/" + id, otherAdmin, review).statusCode());
        assertEquals(200, send("PUT", "/api/staff-request/" + id, admin, review).statusCode());
        assertEquals(409, send("PUT", "/api/staff-request/" + id, admin, review).statusCode());
        assertEquals("APPROVED", json(send("GET", "/api/staff-request/", employee, null)).get(0).get("status").asText());
    }

    @Test
    void rejectsInvalidPeriodsAndUnownedShiftChanges() throws Exception {
        Tenant tenant = createTenant();
        String employee = tokenFor("EMPLOYEE", tenant.getId());
        assertEquals(400, send("POST", "/api/staff-request/", employee,
                "{\"type\":\"SICK\",\"startTime\":\"2027-01-03T09:00:00\",\"endTime\":\"2027-01-02T09:00:00\"}").statusCode());
        long assignmentId = assignmentFor(tenant.getId(), null);
        assertEquals(404, send("POST", "/api/staff-request/", employee,
                "{\"type\":\"SHIFT_CHANGE\",\"assignmentId\":" + assignmentId + ",\"startTime\":\"2027-01-03T09:00:00\",\"endTime\":\"2027-01-03T17:00:00\"}").statusCode());
    }

    @Test
    void responsibleWithoutCategorySeesOwnCalendarAndCanRequestShiftChange() throws Exception {
        Tenant tenant = createTenant();
        String email = UUID.randomUUID() + "@example.com";
        User user = userDAO.create(new User(null, email, PASSWORD, null, tenant.getId(), true, Set.of("USER")));
        var login = send("POST", "/api/auth/login", null, "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
        String token = json(login).get("token").asText();
        long assignmentId = assignmentFor(tenant.getId(), user.getId());
        var calendar = send("GET", "/api/assignment/all", token, null);
        assertEquals(200, calendar.statusCode(), calendar.body());
        assertEquals(1, json(calendar).size());
        assertTrue(json(calendar).get(0).get("assignedToCurrentUser").asBoolean());
        assertEquals(201, send("POST", "/api/staff-request/", token,
                "{\"type\":\"SHIFT_CHANGE\",\"assignmentId\":" + assignmentId + ",\"startTime\":\"2027-01-03T09:00:00\",\"endTime\":\"2027-01-03T17:00:00\"}").statusCode());
    }

    @Test
    void migrationCanBeAppliedTwiceToAnExistingDatabase() throws Exception {
        String sql = java.nio.file.Files.readString(java.nio.file.Path.of("db/2026-12-17_venues_staff_requests.sql"));
        try (var connection = java.sql.DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            statement.execute(sql);
            statement.execute(sql);
            String addresses = java.nio.file.Files.readString(java.nio.file.Path.of("db/2026-12-17_verified_addresses.sql"));
            statement.execute(addresses);
            statement.execute(addresses);
            String notifications = java.nio.file.Files.readString(java.nio.file.Path.of("db/2026-12-17_shift_notifications.sql"));
            statement.execute(notifications); statement.execute(notifications);
        }
    }

    @Test
    void verifiedVenueAndAssignmentPersistCanonicalAddressAndId() {
        Tenant tenant = createTenant();
        try (var registry = new app.support.AddressRegistryStub()) {
            var venues = new app.services.entityServices.VenueService(emf, registry.client());
            var venue = venues.save(null, new app.services.entityServices.VenueService.Input("Verified hall", "Untrusted text", null, true, AddressRegistryStub.ID), tenant.getId());
            assertEquals(AddressRegistryStub.LABEL, venues.find(venue.getId(), tenant.getId()).getAddress());
            assertEquals(AddressRegistryStub.ID, venues.find(venue.getId(), tenant.getId()).getAddressId());
            var assignments = new app.services.entityServices.AssignmentService(emf, registry.client());
            var dto = new app.dto.AssignmentDTO(); dto.setName("Verified assignment"); dto.setVenueId(venue.getId());
            var created = assignments.create(dto, tenant.getId());
            assertEquals(AddressRegistryStub.ID, created.getAddressId());
            assertEquals(AddressRegistryStub.LABEL, created.getAddress());
            dto.setName("Direct verified assignment"); dto.setVenueId(null); dto.setAddress("Untrusted text"); dto.setAddressId(AddressRegistryStub.ID);
            var direct = assignments.create(dto, tenant.getId());
            assertEquals(AddressRegistryStub.LABEL, direct.getAddress());
            registry.respondWith(503, "down");
            dto.setName("Failed verification");
            assertThrows(app.exceptions.ApiException.class, () -> assignments.create(dto, tenant.getId()));
            assertEquals(2, assignments.getAll(tenant.getId(), false).size());
        }
    }

    @Test
    void shiftEditsNotifyResponsibleAndDelegatesOnceButNotUnrelatedUsers() throws Exception {
        Tenant tenant = createTenant();
        User responsible = notificationUser(tenant.getId());
        User delegate = notificationUser(tenant.getId());
        User unrelated = notificationUser(tenant.getId());
        long assignmentId = assignmentFor(tenant.getId(), responsible.getId());
        var delegation = new app.services.entityServices.AssignmentDelegationService(emf);
        delegation.delegate(assignmentId, delegate.getId(), tenant.getId(), responsible.getId(), "test");
        var inbox = new app.services.entityServices.ShiftNotificationService(emf);
        assertEquals(1, inbox.list(tenant.getId(), delegate.getId()).unreadCount());
        String admin = tokenFor("ADMIN", tenant.getId());
        var original = json(send("GET", "/api/assignment/" + assignmentId, admin, null));
        String update = "{\"name\":\"Changed shift\",\"version\":" + original.get("version") + ",\"assignedEmployeeId\":" + responsible.getId() + ",\"startTime\":\"2027-02-01T10:00:00\",\"estimatedMinutes\":120,\"notes\":\"Bring uniform\"}";
        var changed = send("PUT", "/api/assignment/" + assignmentId, admin, update);
        assertEquals(200, changed.statusCode(), changed.body());
        assertEquals(1, inbox.list(tenant.getId(), responsible.getId()).unreadCount());
        assertEquals(2, inbox.list(tenant.getId(), delegate.getId()).unreadCount());
        assertEquals(0, inbox.list(tenant.getId(), unrelated.getId()).unreadCount());
        String message = inbox.list(tenant.getId(), responsible.getId()).items().get(0).getMessage();
        assertTrue(message.contains("time")); assertTrue(message.contains("notes"));
        var repeated = send("PUT", "/api/assignment/" + assignmentId, admin, changed.body());
        assertEquals(200, repeated.statusCode(), repeated.body());
        assertEquals(1, inbox.list(tenant.getId(), responsible.getId()).unreadCount());
        assertEquals(409, send("PUT", "/api/assignment/" + assignmentId, admin, update).statusCode());
        assertEquals(1, inbox.list(tenant.getId(), responsible.getId()).unreadCount());
        var reassigned = send("PUT", "/api/assignment/" + assignmentId + "/responsible", admin, "{\"assignedEmployeeId\":" + unrelated.getId() + "}");
        assertEquals(200, reassigned.statusCode(), reassigned.body());
        assertEquals(2, inbox.list(tenant.getId(), responsible.getId()).unreadCount());
        assertEquals(3, inbox.list(tenant.getId(), delegate.getId()).unreadCount());
        assertEquals(1, inbox.list(tenant.getId(), unrelated.getId()).unreadCount());
    }

    @Test
    void inboxReadStatusIsPrivatePersistentAndDoesNotSwallowNewArrivals() throws Exception {
        Tenant tenant = createTenant();
        User employee = notificationUser(tenant.getId());
        User colleague = notificationUser(tenant.getId());
        long id = assignmentFor(tenant.getId(), employee.getId());
        var service = new app.services.entityServices.AssignmentService(emf);
        var dto = service.getById(id, tenant.getId(), false); dto.setNotes("First update"); service.update(id, dto, tenant.getId());
        String token = notificationToken(employee);
        var inbox = json(send("GET", "/api/notification/", token, null));
        assertEquals(1, inbox.get("unreadCount").asInt());
        long notificationId = inbox.get("items").get(0).get("id").asLong();
        assertEquals(0, json(send("GET", "/api/notification/", notificationToken(colleague), null)).get("unreadCount").asInt());
        assertEquals(404, send("PUT", "/api/notification/" + notificationId + "/read", notificationToken(colleague), null).statusCode());
        assertEquals(404, send("PUT", "/api/notification/" + notificationId + "/read", tokenFor("ADMIN", createTenant().getId()), null).statusCode());
        dto = service.getById(id, tenant.getId(), false); dto.setNotes("Second update"); service.update(id, dto, tenant.getId());
        assertEquals(204, send("PUT", "/api/notification/read-all", token, "{\"throughId\":" + notificationId + "}").statusCode());
        var after = json(send("GET", "/api/notification/", token, null));
        assertEquals(1, after.get("unreadCount").asInt());
        assertFalse(after.get("items").get(1).get("readAt").isNull());
        long newest = after.get("items").get(0).get("id").asLong();
        assertEquals(204, send("PUT", "/api/notification/" + newest + "/read", token, null).statusCode());
        assertEquals(204, send("PUT", "/api/notification/" + newest + "/read", token, null).statusCode());
        assertEquals(0, json(send("GET", "/api/notification/", token, null)).get("unreadCount").asInt());
    }

    private static User notificationUser(Long tenantId) {
        return userDAO.create(new User(null, UUID.randomUUID() + "@example.com", PASSWORD, null, tenantId, true, Set.of("USER")));
    }
    private static String notificationToken(User user) throws Exception {
        return json(send("POST", "/api/auth/login", null, "{\"email\":\"" + user.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}")).get("token").asText();
    }

    private static long assignmentFor(Long tenantId, Long employeeId) {
        try (EntityManager em = emf.createEntityManager()) {
            em.getTransaction().begin();
            User employee = employeeId == null ? null : em.find(User.class, employeeId);
            Assignment assignment = new Assignment(null, "Assignment " + UUID.randomUUID(), tenantId, true);
            assignment.setState(AssignmentState.PLANNED);
            assignment.setAssignedEmployee(employee);
            em.persist(assignment);
            em.getTransaction().commit();
            return assignment.getId();
        }
    }

    private static Tenant createTenant() {
        try (EntityManager em = emf.createEntityManager()) {
            em.getTransaction().begin();
            Tenant tenant = new Tenant(null, "tenant-" + UUID.randomUUID());
            em.persist(tenant);
            em.getTransaction().commit();
            return tenant;
        }
    }

    private static String tokenFor(String role, long tenantId) throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        userDAO.create(new User(null, email, PASSWORD, null, tenantId, true, Set.of(role)));

        HttpResponse<String> login = send("POST", "/api/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
        assertEquals(200, login.statusCode());
        return json(login).get("token").asText();
    }

    private static Set<String> dbQualificationNames(Long userId) {
        User user = userDAO.getById(userId);
        Set<String> names = new java.util.HashSet<>();
        user.getQualifications().forEach(qualification -> names.add(qualification.getName()));
        return names;
    }

    private static Set<String> qualificationNamesFrom(JsonNode user) {
        Set<String> names = new java.util.HashSet<>();
        user.get("qualifications").forEach(node -> names.add(node.get("name").asText()));
        return names;
    }

    private static HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        builder.method(method, body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body));
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode json(HttpResponse<String> response) throws Exception {
        return objectMapper.readTree(response.body());
    }
}
