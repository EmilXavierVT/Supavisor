package app.config;

import app.entities.*;
import org.hibernate.cfg.Configuration;

final class EntityRegistry {

    private EntityRegistry() {}

    static void registerEntities(Configuration configuration) {
        configuration.addAnnotatedClass(User.class);
        configuration.addAnnotatedClass(ShiftNotification.class);
        configuration.addAnnotatedClass(BrowserPushSubscription.class);
        configuration.addAnnotatedClass(PushDelivery.class);
        configuration.addAnnotatedClass(Venue.class);
        configuration.addAnnotatedClass(StaffRequest.class);
        configuration.addAnnotatedClass(Tenant.class);
        configuration.addAnnotatedClass(Assignment.class);
        configuration.addAnnotatedClass(AssignmentHistory.class);
        configuration.addAnnotatedClass(AssignmentAuditHistory.class);
        configuration.addAnnotatedClass(AssignmentStateHistory.class);
        configuration.addAnnotatedClass(AssignmentDelegation.class);
        configuration.addAnnotatedClass(Project.class);
        configuration.addAnnotatedClass(ProjectStatusHistory.class);
        configuration.addAnnotatedClass(Role.class);
        configuration.addAnnotatedClass(Qualification.class);
        configuration.addAnnotatedClass(Customer.class);
        configuration.addAnnotatedClass(Product.class);
    }
}
