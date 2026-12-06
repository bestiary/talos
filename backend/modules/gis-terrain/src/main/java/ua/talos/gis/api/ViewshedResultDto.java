package ua.talos.gis.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record ViewshedResultDto(
        double observerLon,
        double observerLat,
        double observerHeightM,
        double radiusM,
        int visibleCellCount,
        int totalCellCount,
        double visiblePercent,
        Map<String, Object> visibleGeojson
) {
    public ViewshedResultDto {
        visibleGeojson = visibleGeojson == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(visibleGeojson));
    }
}
