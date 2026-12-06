package ua.talos.catalog.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AmmoDefDto(
        UUID id,
        String code,
        String name,
        String description,
        double caliberMm,
        AmmoType ammoType,
        double muzzleVelocityMs,
        double weightKg,
        List<PenetrationPoint> penetrationCurve,
        double blastRadiusM,
        double fragRadiusM,
        double smokeDurationSec,
        double smokeRadiusM,
        double damageHp,
        boolean nonLethal,
        List<String> tags,
        Instant createdAt,
        Instant updatedAt
) {
    public AmmoDefDto {
        penetrationCurve = penetrationCurve == null ? List.of() : List.copyOf(penetrationCurve);
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
