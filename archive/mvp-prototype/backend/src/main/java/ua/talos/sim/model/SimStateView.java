package ua.talos.sim.model;

import ua.talos.scenario.model.TacticalGraphic;
import ua.talos.scenario.model.WeatherType;

import java.util.List;

public record SimStateView(
        double simTime,
        boolean running,
        double timeScale,
        double timeOfDayHours,
        WeatherType weather,
        String scenarioId,
        String scenarioName,
        String mapId,
        String viewerRole, // EXCON, BLUE, RED
        List<SimEntity> entities,
        List<DetectionContact> contacts,
        List<FootprintTrack> tracks,
        List<Projectile> projectiles,
        List<SimEffect> effects,
        List<EwZoneView> ewZones,
        List<TacticalGraphic> graphics,
        List<SimLogEntry> logs,
        SimStats stats,
        int connectedSeats
) {}
