package app.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "venues", uniqueConstraints = @UniqueConstraint(columnNames = {"tenant_id", "name"}))
@Getter @Setter
public class Venue {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private String address;

    @Column(name = "address_id", length = 36)
    private String addressId;
    @Column(length = 1000)
    private String notes;
    @Column(nullable = false)
    private boolean active = true;
}
