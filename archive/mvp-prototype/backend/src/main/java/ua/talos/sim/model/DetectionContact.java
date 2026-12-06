package ua.talos.sim.model;

public record DetectionContact(
        String entityId,
        String observerFaction,
        double x,
        double y,
        double z,
        double headingDeg,
        double lastSeenSimTime,
        double confidence,
        boolean identified,
        String perceivedFaction, // UNKNOWN, CIVILIAN, BLUE, RED
        String perceivedTemplateId,
        String perceivedCallsign,
        String perceivedArchetype3d,
        boolean detained,
        String detectedBySensor
) {}
