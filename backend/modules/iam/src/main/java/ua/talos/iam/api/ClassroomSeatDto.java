package ua.talos.iam.api;

import java.time.Instant;
import java.util.UUID;

public record ClassroomSeatDto(
        UUID id,
        int seatNumber,
        String seatCode,
        String label,
        RoleCode defaultRole,
        UUID assignedUserId,
        String assignedUsername,
        String assignedDisplayName,
        String assignedOobNodeRef,
        boolean quickLoginEnabled,
        SeatStatus status,
        String lastIp,
        Instant lastSeenAt,
        long activeSessionCount
) {
}
