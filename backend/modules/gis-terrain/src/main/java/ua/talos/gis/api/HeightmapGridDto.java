package ua.talos.gis.api;

import java.util.UUID;

public record HeightmapGridDto(
        UUID mapId,
        int lod,
        int cols,
        int rows,
        double minLon,
        double minLat,
        double maxLon,
        double maxLat,
        double widthM,
        double heightM,
        double minElevationM,
        double maxElevationM,
        float[] elevations
) {
}
