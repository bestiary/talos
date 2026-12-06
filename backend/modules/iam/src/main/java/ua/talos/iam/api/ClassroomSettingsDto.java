package ua.talos.iam.api;

import java.time.Instant;

public record ClassroomSettingsDto(
        String classroomName,
        boolean quickSeatLoginEnabled,
        int maxSeats,
        Instant updatedAt
) {
}
