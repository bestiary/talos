package ua.talos.assets.api;

import java.time.Instant;
import java.util.UUID;

public record TexturePackDto(
        UUID id,
        String name,
        String description,
        TextureCategory category,
        String albedoUrl,
        String normalUrl,
        String roughnessMetalnessUrl,
        String thermalUrl,
        String baseColorHex,
        double roughnessFactor,
        double metalnessFactor,
        double thermalHeatLevel,
        String createdBy,
        Instant createdAt,
        Instant updatedAt
) {
}
