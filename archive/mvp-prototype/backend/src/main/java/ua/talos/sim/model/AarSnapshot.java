package ua.talos.sim.model;

import java.util.List;

public record AarSnapshot(
        double simTime,
        int blueAlive,
        int redAlive,
        int blueCasualties,
        int redCasualties,
        int detainedCount,
        int shotsFired,
        List<AarEntityState> entities
) {}
