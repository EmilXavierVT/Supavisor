package app.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import app.entities.AssignmentState;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssignmentDTO {

    private Long id;
    private Long version;
    private String name;
    private Long tenantId;
    private Boolean isActive;
    private Boolean isFlagged;
    private Integer missingEmployeeCount;
    private String address;
    private String addressId;
    private Long venueId;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String venueName;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Boolean assignedToCurrentUser;
    private String notes;
    private Integer estimatedMinutes;
    private BigDecimal cost;
    private LocalDateTime startTime;
    private LocalDateTime estimatedEndTime;
    private AssignmentState state;
    private Instant checkInAt;
    private Instant checkOutAt;
    private String overrideReason;
    private Long assignedEmployeeId;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String assignedEmployeeName;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Setter(AccessLevel.NONE)
    @Builder.Default
    private Set<QualificationDTO> assignedEmployeeQualifications = new HashSet<>();
    @Setter(AccessLevel.NONE)
    @Builder.Default
    private List<Long> productIds = new ArrayList<>();
    @Setter(AccessLevel.NONE)
    @Builder.Default
    private List<AssignmentResourceRequirementDTO> resourceRequirements = new ArrayList<>();
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Setter(AccessLevel.NONE)
    @Builder.Default
    private List<AssignmentDelegationDTO> assignedEmployees = new ArrayList<>();

    public AssignmentDTO(Long id, String name, Long tenantId, Boolean isActive) {
        this.id = id;
        this.name = name;
        this.tenantId = tenantId;
        this.isActive = isActive;
    }

    public void setProductIds(List<Long> productIds) {
        this.productIds = productIds == null ? new ArrayList<>() : new ArrayList<>(productIds);
    }

    public void setResourceRequirements(List<AssignmentResourceRequirementDTO> resourceRequirements) {
        this.resourceRequirements = resourceRequirements == null ? new ArrayList<>() : new ArrayList<>(resourceRequirements);
    }

    public void setAssignedEmployeeQualifications(Set<QualificationDTO> assignedEmployeeQualifications) {
        this.assignedEmployeeQualifications = assignedEmployeeQualifications == null ? new HashSet<>() : new HashSet<>(assignedEmployeeQualifications);
    }

    public void setAssignedEmployees(List<AssignmentDelegationDTO> assignedEmployees) {
        this.assignedEmployees = assignedEmployees == null ? new ArrayList<>() : new ArrayList<>(assignedEmployees);
    }
}
