package ua.talos.iam.api;

import java.util.List;

/**
 * Core RBAC roles defined in TALOS specification (Section 4.2).
 */
public enum RoleCode {
    ADMIN,
    EXCON,
    BLUE_COMMANDER,
    RED_COMMANDER,
    SUB_UNIT_OPERATOR,
    OBSERVER;

    public boolean isAdmin() {
        return this == ADMIN;
    }

    public boolean canManageClassroom() {
        return this == ADMIN || this == EXCON;
    }

    public boolean canControlSimulation() {
        return this == ADMIN || this == EXCON;
    }

    public boolean canSwitchPreviewRole() {
        return this == ADMIN || this == EXCON;
    }

    public List<String> defaultPermissions() {
        return switch (this) {
            case ADMIN -> List.of(
                    "iam:manage", "classroom:manage", "audit:read",
                    "assets:write", "catalog:write", "maps:write", "scenarios:write",
                    "sim:control", "excon:manage", "orders:issue", "aar:manage"
            );
            case EXCON -> List.of(
                    "classroom:manage", "audit:read",
                    "scenarios:write", "sim:control", "excon:manage", "orders:issue", "aar:manage"
            );
            case BLUE_COMMANDER -> List.of("orders:issue", "faction:blue", "tactical:view", "aar:view");
            case RED_COMMANDER -> List.of("orders:issue", "faction:red", "tactical:view", "aar:view");
            case SUB_UNIT_OPERATOR -> List.of("orders:issue:subunit", "tactical:view");
            case OBSERVER -> List.of("tactical:view", "aar:view");
        };
    }
}
