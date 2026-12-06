package ua.talos.sim.model;

import java.util.List;

public record AarEntityState(
        String id,
        String callsign,
        String faction,
        String templateId,
        double x,
        double y,
        double z,
        double headingDeg,
        double health,
        double maxHealth,
        boolean alive,
        boolean detained
) {}
