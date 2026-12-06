package ua.talos.catalog.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CommsDefDto(
        UUID id,
        String code,
        String name,
        String description,
        String frequencyBand,
        double powerWatts,
        double maxRangeKm,
        double ewResistance,
        boolean encrypted,
        boolean canRelay,
        boolean uavRelayCapable,
        List<String> tags,
        Instant createdAt,
        Instant updatedAt
) {
    public CommsDefDto {
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
