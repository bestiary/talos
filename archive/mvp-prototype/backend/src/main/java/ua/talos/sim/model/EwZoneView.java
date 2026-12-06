package ua.talos.sim.model;

public record EwZoneView(
        String entityId,
        String faction,
        String name,
        double x,
        double y,
        double radiusM,
        boolean jamUavControl,
        boolean jamGnss,
        boolean jamRadioComms
) {}
