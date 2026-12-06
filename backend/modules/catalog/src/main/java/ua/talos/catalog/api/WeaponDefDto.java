package ua.talos.catalog.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record WeaponDefDto(
        UUID id,
        String code,
        String name,
        String description,
        WeaponCategory category,
        GuidanceType guidanceType,
        List<UUID> compatibleAmmoIds,
        double minRangeM,
        double effectiveRangeM,
        double maxRangeM,
        double rateOfFireRpm,
        int burstSize,
        double reloadTimeSec,
        double cepM,
        boolean stabilized,
        boolean indirectFire,
        double projectileFlightSpeedMs,
        List<String> tags,
        Instant createdAt,
        Instant updatedAt
) {
    public WeaponDefDto {
        compatibleAmmoIds = compatibleAmmoIds == null ? List.of() : List.copyOf(compatibleAmmoIds);
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
