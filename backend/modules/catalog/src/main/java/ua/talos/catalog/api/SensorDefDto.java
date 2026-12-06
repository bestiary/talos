package ua.talos.catalog.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SensorDefDto(
        UUID id,
        String code,
        String name,
        String description,
        SensorType sensorType,
        double detectionRangeM,
        double recognitionRangeM,
        double identificationRangeM,
        double fovDeg,
        double nightEffectiveness,
        double foliagePenetration,
        double smokeWeatherPenetration,
        boolean detectsFootprints,
        boolean passive,
        boolean requiresLos,
        List<String> tags,
        Instant createdAt,
        Instant updatedAt
) {
    public SensorDefDto {
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
