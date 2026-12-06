package ua.talos.gis.api;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record MapObjectDto(
        UUID id,
        UUID mapId,
        UUID templateId,
        String name,
        String source,
        Long osmId,
        double lon,
        double lat,
        double elevationM,
        double rotationDeg,
        double scale,
        UUID overrideAssetId,
        UUID overrideMaterialId,
        String overrideSidc,
        Map<String, Object> overrideProps,
        Map<String, Object> footprintGeojson,
        Instant createdAt,
        Instant updatedAt
) {
    public MapObjectDto {
        source = (source == null || source.isBlank()) ? "MANUAL" : source;
        overrideProps = overrideProps == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(overrideProps));
        footprintGeojson = footprintGeojson == null
                ? null
                : Collections.unmodifiableMap(new LinkedHashMap<>(footprintGeojson));
    }
}
