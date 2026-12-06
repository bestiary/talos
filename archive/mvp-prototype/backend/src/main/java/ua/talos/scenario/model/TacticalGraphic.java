package ua.talos.scenario.model;

import java.util.List;

public record TacticalGraphic(
        String id,
        Faction faction,
        String type,   // PHASE_LINE, BOUNDARY, AXIS, OBJ, ZONE, NO_FIRE
        String label,
        String color,
        List<double[]> points
) {}
