package ua.talos.iam.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.iam.api.RoleCode;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "audit_log", schema = "iam")
public class AuditLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @Column(name = "actor_username", length = 64, nullable = false)
    private String actorUsername;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", length = 32, nullable = false)
    private RoleCode actorRole;

    @Column(name = "seat_code", length = 32)
    private String seatCode;

    @Column(name = "action", length = 64, nullable = false)
    private String action;

    @Column(name = "target_type", length = 64)
    private String targetType;

    @Column(name = "target_id", length = 128)
    private String targetId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details_jsonb", columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> details = new HashMap<>();

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    protected AuditLogEntity() {
    }

    public AuditLogEntity(
            Instant occurredAt,
            UUID actorUserId,
            String actorUsername,
            RoleCode actorRole,
            String seatCode,
            String action,
            String targetType,
            String targetId,
            Map<String, Object> details,
            String ipAddress
    ) {
        this.occurredAt = occurredAt;
        this.actorUserId = actorUserId;
        this.actorUsername = actorUsername;
        this.actorRole = actorRole;
        this.seatCode = seatCode;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.details = details == null ? Map.of() : new HashMap<>(details);
        this.ipAddress = ipAddress;
    }

    public Long getId() {
        return id;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public String getActorUsername() {
        return actorUsername;
    }

    public RoleCode getActorRole() {
        return actorRole;
    }

    public String getSeatCode() {
        return seatCode;
    }

    public String getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    public String getIpAddress() {
        return ipAddress;
    }
}
