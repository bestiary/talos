package ua.talos.catalog.api;

import java.util.List;

public record ArmorProfile(
        double frontKeMm,
        double sideKeMm,
        double rearKeMm,
        double topKeMm,
        double frontCeMm,
        double sideCeMm,
        double rearCeMm,
        double topCeMm,
        boolean hasEra,
        boolean hasAps,
        int crewCount,
        double maxHp,
        List<String> criticalModules
) {
    public ArmorProfile {
        criticalModules = criticalModules == null ? List.of() : List.copyOf(criticalModules);
    }

    public static ArmorProfile defaultProfile() {
        return new ArmorProfile(
                0, 0, 0, 0,
                0, 0, 0, 0,
                false, false,
                1, 100.0,
                List.of()
        );
    }
}
