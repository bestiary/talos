package ua.talos.gis.api;

public record LosProfileSample(
        double distanceM,
        double lon,
        double lat,
        double terrainM,
        double obstacleTopM,
        double rayHeightM,
        double curvatureDropM,
        SurfaceType surfaceType
) {
}
