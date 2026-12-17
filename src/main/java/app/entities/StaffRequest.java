package app.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;
import java.time.LocalDateTime;

@Entity @Table(name = "staff_requests") @Getter @Setter
public class StaffRequest {
    public enum Type { SHIFT_CHANGE, SICK, TIME_OFF }
    public enum Status { PENDING, APPROVED, REJECTED }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Version private long version;
    @Column(name = "tenant_id", nullable = false) private Long tenantId;
    @Column(name = "employee_id", nullable = false) private Long employeeId;
    @Column(name = "assignment_id") private Long assignmentId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Type type;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Status status = Status.PENDING;
    @Column(name = "start_time", nullable = false) private LocalDateTime startTime;
    @Column(name = "end_time", nullable = false) private LocalDateTime endTime;
    @Column(length = 1000) private String message;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "reviewed_by") private Long reviewedBy;
    @Column(name = "reviewed_at") private Instant reviewedAt;
}
