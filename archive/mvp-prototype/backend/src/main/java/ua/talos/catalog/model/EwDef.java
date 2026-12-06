package ua.talos.catalog.model;

public record EwDef(
        String id,
        String name,
        double radiusM,
        boolean jamUavControl,
        boolean jamGnss,
        boolean jamRadioComms,
        double power,
        String description
) {}
