package ua.talos.catalog.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EwDefDto(
        UUID id,
        String code,
        String name,
        String description,
        EwPattern pattern,
        double radiusM,
        double sectorAngleDeg,
        double jammingPower,
        boolean suppressesUav,
        boolean suppressesFpv,
        boolean suppressesGnss,
        boolean suppressesVhfUhf,
        List<String> tags,
        Instant createdAt,
        Instant updatedAt
) {
    public EwDefDto {
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
