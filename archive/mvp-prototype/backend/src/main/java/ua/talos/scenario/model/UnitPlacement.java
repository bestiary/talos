package ua.talos.scenario.model;

public record UnitPlacement(
        String id,
        String callsign,
        String templateId,
        Faction faction,
        String parentId,
        String seatRole,
        double x,
        double y,
        double headingDeg,
        boolean disguisedAsCivilian,
        boolean isViolator,
        String initialOrderType,
        Double targetX,
        Double targetY
) {}
