package ua.talos.terrain.model;

public record TerrainBrushRequest(
        String mode,       // RAISE, LOWER, FLATTEN, SMOOTH, SURFACE
        double worldX,
        double worldY,
        double radiusM,
        double strength,
        int surfaceCode,
        double targetElevation
) {}
