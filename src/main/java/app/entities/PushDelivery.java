package app.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

@Entity @Table(name = "push_deliveries", uniqueConstraints = @UniqueConstraint(columnNames = {"notification_id", "subscription_id"})) @Getter @Setter
public class PushDelivery {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "notification_id") private ShiftNotification notification;
    @ManyToOne(optional = false) @JoinColumn(name = "subscription_id") private BrowserPushSubscription subscription;
    @Column(nullable = false) private int attempts;
    @Column(name = "next_attempt_at", nullable = false) private Instant nextAttemptAt;
    @Column(name = "completed_at") private Instant completedAt;
}
