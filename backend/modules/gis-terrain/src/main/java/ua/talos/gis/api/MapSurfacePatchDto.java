package ua.talos.gis.api;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record MapSurfacePatchDto(
        UUID id,
        UUID mapId,
        String name,
        SurfaceType surfaceType,
        Map<String, Object> geojson,
        Map<String, Object> props,
        Instant createdAt,
        Instant updatedAt
) {
    public MapSurfacePatchDto {
        geojson = geojson == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(geojson));
        props = props == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(props));
    }
}
