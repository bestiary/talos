package ua.talos.iam.api;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEntryDto(
        long id,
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
}
