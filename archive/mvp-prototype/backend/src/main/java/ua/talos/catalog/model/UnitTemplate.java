package ua.talos.catalog.model;

import java.util.List;

public record UnitTemplate(
        String id,
        String name,
        String shortName,
        UnitCategory category,
        String defaultFaction,
        String sidc,
        String archetype3d,
        int personnelCount,
        double maxHealth,
        double thermalSignature,
        double visualSignature,
        double radarCrossSection,
        double radioRangeM,
        ArmorProfile armor,
        MobilityProfile mobility,
        List<String> weaponIds,
        List<String> sensorIds,
        List<String> ewIds,
        boolean canInspect,
        boolean canDetain,
        boolean canDeployTraps,
        String description
) {}
