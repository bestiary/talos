package ua.talos.scenario.model;

import java.util.List;

public record ScenarioDef(
        String id,
        String name,
        String description,
        String mode, // COMBINED_ARMS, BORDER_SECURITY
        String mapId,
        double timeOfDayHours,
        WeatherType weather,
        List<UnitPlacement> placements,
        List<TacticalGraphic> graphics
) {}
