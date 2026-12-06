package ua.talos.gis.api;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record TerrainMapDto(
        UUID id,
        String name,
        String description,
        MapScalePreset scalePreset,
        double minLon,
        double minLat,
        double maxLon,
        double maxLat,
        double centerLon,
        double centerLat,
        int utmSrid,
        double widthM,
        double heightM,
        int demGridCols,
        int demGridRows,
        double demResolutionM,
        double minElevationM,
        double maxElevationM,
        Map<String, Object> lodManifest,
        MapStatus status,
        int progressPct,
        String statusMessage,
        long objectCount,
        long patchCount,
        String createdBy,
        Instant createdAt,
        Instant updatedAt
) {
    public TerrainMapDto {
        lodManifest = lodManifest == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(lodManifest));
    }
}
