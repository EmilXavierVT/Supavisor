package app.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

@Entity @Table(name = "shift_notifications") @Getter @Setter
public class ShiftNotification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "tenant_id", nullable = false) private Long tenantId;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "assignment_id", nullable = false) private Long assignmentId;
    @Column(name = "assignment_name", nullable = false) private String assignmentName;
    @Column(nullable = false, length = 1000) private String message;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "read_at") private Instant readAt;
    @Column(name = "cleared_at") private Instant clearedAt;
}
