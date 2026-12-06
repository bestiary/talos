package ua.talos.iam.api;

import java.time.Instant;
import java.util.UUID;

public record UserSummaryDto(
        UUID id,
        String username,
        String displayName,
        RoleCode role,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
