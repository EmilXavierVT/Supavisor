package app.services.routeSecurity.subRoutes;

import app.dto.UserDTO;
import app.exceptions.ApiException;
import app.services.entityServices.VenueService;
import app.services.entityServices.StaffRequestService;
import app.services.routeSecurity.Role;
import io.javalin.apibuilder.EndpointGroup;
import io.javalin.http.Context;
import jakarta.persistence.EntityManagerFactory;
import static io.javalin.apibuilder.ApiBuilder.*;

public class PlanningRoutes {
    private final VenueService venues;
    private final StaffRequestService requests;
    public PlanningRoutes(EntityManagerFactory emf) { venues = new VenueService(emf); requests = new StaffRequestService(emf); }
    public EndpointGroup getRoutes() {
        return () -> {
            var registry = app.services.address.AddressRegistry.fromEnvironment();
            path("/address", () -> {
                get("/search", ctx -> ctx.json(registry.search(ctx.queryParam("q"))), Role.ADMIN, Role.USER, Role.EMPLOYEE);
                get("/{id}", ctx -> {
                    String id = ctx.pathParam("id");
                    ctx.json(new app.services.address.AddressVerification.Address(id, registry.verifyId(id)));
                }, Role.ADMIN, Role.USER, Role.EMPLOYEE);
            });
            path("/venue", () -> {
                get("/all", ctx -> ctx.json(venues.list(caller(ctx).getTenantId())), Role.ADMIN, Role.USER, Role.EMPLOYEE);
                post("/", ctx -> ctx.status(201).json(venues.save(null, ctx.bodyValidator(VenueService.Input.class).get(), caller(ctx).getTenantId())), Role.ADMIN);
                put("/{id}", ctx -> ctx.json(venues.save(ctx.pathParamAsClass("id", Long.class).get(), ctx.bodyValidator(VenueService.Input.class).get(), caller(ctx).getTenantId())), Role.ADMIN);
            });
            path("/staff-request", () -> {
                get("/", ctx -> {
                    var user = caller(ctx);
                    boolean admin = user.getRoles().stream().anyMatch("ADMIN"::equalsIgnoreCase);
                    ctx.json(requests.list(user.getTenantId(), admin ? null : user.getId()));
                }, Role.ADMIN, Role.USER, Role.EMPLOYEE);
                post("/", ctx -> { var user = caller(ctx); ctx.status(201).json(requests.create(ctx.bodyValidator(StaffRequestService.Input.class).get(), user.getTenantId(), user.getId())); }, Role.ADMIN, Role.USER, Role.EMPLOYEE);
                put("/{id}", ctx -> { var user = caller(ctx); ctx.json(requests.review(ctx.pathParamAsClass("id", Long.class).get(), ctx.bodyValidator(StaffRequestService.Review.class).get(), user.getTenantId(), user.getId())); }, Role.ADMIN);
            });
        };
    }
    private static UserDTO caller(Context ctx) {
        UserDTO user = ctx.attribute("user");
        if (user == null || user.getId() == null || user.getTenantId() == null) throw new ApiException(401, "Not authenticated");
        return user;
    }
}
