package ua.talos.sim.model;

import ua.talos.scenario.model.TacticalGraphic;
import ua.talos.scenario.model.WeatherType;

import java.util.List;

public record SimStats(
        int blueTotal,
        int blueAlive,
        int redTotal,
        int redAlive,
        int civilianTotal,
        int detainedCount,
        int shotsFired,
        int hitsLanded
) {}
