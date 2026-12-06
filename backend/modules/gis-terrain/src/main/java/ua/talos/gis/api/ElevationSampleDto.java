package ua.talos.gis.api;

public record ElevationSampleDto(
        double lon,
        double lat,
        double elevationM,
        SurfaceType surfaceType
) {
}
