package ua.talos.iam.api;

import ua.talos.shared.api.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record IamAuditEvent(
        Instant occurredAt,
        String action,
        UUID actorUserId,
        String actorUsername,
        RoleCode actorRole,
        String seatCode
) implements DomainEvent {

    @Override
    public String eventType() {
        return "IAM_" + action;
    }
}
