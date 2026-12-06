package ua.talos.shared.api;

import java.util.UUID;

/**
 * Lightweight module-neutral representation of the currently authenticated principal.
 */
public record AuthenticatedUser(
        UUID userId,
        String username,
        String activeRole,
        String seatCode
) {
    public boolean isAdminOrExcon() {
        return "ADMIN".equals(activeRole) || "EXCON".equals(activeRole);
    }

    public boolean isAdmin() {
        return "ADMIN".equals(activeRole);
    }
}
