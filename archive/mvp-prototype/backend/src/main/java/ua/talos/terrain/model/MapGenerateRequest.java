package ua.talos.terrain.model;

public record MapGenerateRequest(
        String name,
        String description,
        int gridWidth,
        int gridHeight,
        double cellSizeM,
        String preset, // BORDER_FOREST, RIVER_CROSSING, HILLS_STEPPE, URBAN_VILLAGE, FLAT_BLANK
        long seed,
        double originLat,
        double originLon
) {}
