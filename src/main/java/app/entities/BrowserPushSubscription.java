package app.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

@Entity @Table(name = "browser_push_subscriptions") @Getter @Setter
public class BrowserPushSubscription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "tenant_id", nullable = false) private Long tenantId;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "endpoint_hash", nullable = false, unique = true, length = 64) private String endpointHash;
    @Column(nullable = false, length = 2048) private String endpoint;
    @Column(nullable = false, length = 128) private String p256dh;
    @Column(nullable = false, length = 64) private String auth;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
}
