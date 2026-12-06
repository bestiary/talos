package ua.talos.sim.model;

public record SimEffect(
        String id,
        String type, // TRACER, EXPLOSION, MORTAR_BURST, SMOKE, TRAP_ALERT, DETAIN, EW_PULSE
        double x,
        double y,
        double z,
        double radiusM,
        double createdSimTime,
        double durationSec
) {}
