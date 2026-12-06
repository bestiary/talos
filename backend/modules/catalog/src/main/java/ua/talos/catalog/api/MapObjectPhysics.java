package ua.talos.catalog.api;

import java.util.List;

public record MapObjectPhysics(
        double heightM,
        double widthM,
        double lengthM,
        boolean blocksLos,
        double losOpacity,
        PassabilityType passability,
        double coverLevel,
        double protectionRhaMm,
        double maxHp,
        boolean destructible,
        double bridgeCapacityTons,
        int garrisonCapacity,
        List<String> osmMatchTags
) {
    public MapObjectPhysics {
        passability = passability == null ? PassabilityType.IMPASSABLE : passability;
        osmMatchTags = osmMatchTags == null ? List.of() : List.copyOf(osmMatchTags);
    }

    public static MapObjectPhysics defaultPhysics() {
        return new MapObjectPhysics(
                4.0, 6.0, 8.0,
                true, 1.0,
                PassabilityType.IMPASSABLE,
                0.5, 20.0, 200.0,
                true, 0.0, 0,
                List.of()
        );
    }
}
