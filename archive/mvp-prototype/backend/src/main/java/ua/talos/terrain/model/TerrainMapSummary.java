package ua.talos.terrain.model;

public record TerrainMapSummary(
        String id,
        String name,
        String description,
        String regionType,
        int gridWidth,
        int gridHeight,
        double cellSizeM,
        double widthM,
        double heightM,
        int buildingCount,
        int trapCount
) {}
