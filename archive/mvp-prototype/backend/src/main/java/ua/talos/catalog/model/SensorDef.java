package ua.talos.catalog.model;

public record SensorDef(
        String id,
        String name,
        SensorType type,
        double maxRangeM,
        double fovDeg,
        double detectionPower,
        double nightEfficiency,
        double foliagePenetration,
        boolean detectsThermal,
        boolean detectsFootprints,
        String description
) {}
