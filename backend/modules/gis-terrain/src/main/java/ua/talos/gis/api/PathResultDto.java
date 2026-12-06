package ua.talos.gis.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record PathResultDto(
        boolean reachable,
        double totalDistanceM,
        double estimatedDurationSec,
        double maxSlopeDeg,
        boolean crossesMinefield,
        List<String> usedBridgeNames,
        List<PathWaypoint> waypoints,
        Map<String, Object> geojson
) {
    public PathResultDto {
        usedBridgeNames = usedBridgeNames == null ? List.of() : List.copyOf(usedBridgeNames);
        waypoints = waypoints == null ? List.of() : List.copyOf(waypoints);
        geojson = geojson == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(geojson));
    }
}
