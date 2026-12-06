package ua.talos.catalog.api;

public record MobilityProfile(
        MobilityDomain domain,
        double maxSpeedRoadKmh,
        double maxSpeedOffroadKmh,
        double maxSlopeDeg,
        double rangeKm,
        double enduranceMin,
        double maxAltitudeM,
        boolean amphibious
) {
    public MobilityProfile {
        domain = domain == null ? MobilityDomain.INFANTRY : domain;
    }

    public static MobilityProfile defaultProfile() {
        return new MobilityProfile(MobilityDomain.INFANTRY, 5.0, 4.0, 35.0, 30.0, 480.0, 0.0, false);
    }
}
