package ua.talos.iam.api;

import java.util.List;
import java.util.UUID;

public record ActorContext(
        UUID userId,
        String username,
        String displayName,
        RoleCode baseRole,
        RoleCode activeRole,
        UUID seatId,
        String seatCode,
        String seatLabel,
        UUID sessionId,
        List<String> permissions
) {
}
