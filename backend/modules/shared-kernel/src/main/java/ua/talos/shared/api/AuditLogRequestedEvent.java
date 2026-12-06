package ua.talos.shared.api;

import java.time.Instant;
import java.util.Map;

/**
 * Domain event emitted by any module to request an immutable entry in iam.audit_log without coupling to iam.
 */
public record AuditLogRequestedEvent(
        Instant occurredAt,
        String action,
        String targetType,
        String targetId,
        Map<String, Object> details,
        String ipAddress
) implements DomainEvent {

    public static AuditLogRequestedEvent now(
            String action,
            String targetType,
            String targetId,
            Map<String, Object> details,
            String ipAddress
    ) {
        return new AuditLogRequestedEvent(
                Instant.now(),
                action,
                targetType,
                targetId,
                details == null ? Map.of() : Map.copyOf(details),
                ipAddress
        );
    }

    @Override
    public String eventType() {
        return "AUDIT_" + action;
    }
}
