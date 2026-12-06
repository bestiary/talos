package ua.talos.catalog.model;

public record MobilityProfile(
        MobilityDomain domain,
        double maxSpeedKmh,
        double offroadFactor,
        double forestFactor,
        double slopeLimitDeg,
        boolean amphibious,
        double cruiseAltitudeM,
        double batteryMinutes
) {}
