package ua.talos.catalog.model;

public record WeaponDef(
        String id,
        String name,
        WeaponCategory category,
        double caliberMm,
        double minRangeM,
        double effectiveRangeM,
        double maxRangeM,
        double penetrationMm,
        double heDamage,
        double splashRadiusM,
        double suppressionPower,
        double rateOfFireRpm,
        double projectileSpeedMs,
        double accuracyCepM,
        int defaultAmmo,
        boolean guided,
        boolean antiAir,
        String description
) {}
