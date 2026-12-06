package ua.talos.sim.model;

public record SimLogEntry(
        double simTime,
        String category, // COMBAT, DETECTION, BORDER, ORDER, ARTILLERY, EW, EXCON
        String faction,  // ALL, BLUE, RED
        String message,
        Double x,
        Double y
) {}
