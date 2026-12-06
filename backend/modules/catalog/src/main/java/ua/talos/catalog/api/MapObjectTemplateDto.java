package ua.talos.catalog.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MapObjectTemplateDto(
        UUID id,
        String code,
        String name,
        String description,
        MapObjectCategory category,
        String sidc20,
        VectorStyle vectorStyle,
        UUID defaultAssetId,
        UUID defaultMaterialId,
        MapObjectPhysics physics,
        List<String> tags,
        String createdBy,
        Instant createdAt,
        Instant updatedAt
) {
    public MapObjectTemplateDto {
        vectorStyle = vectorStyle == null ? VectorStyle.defaultStyle() : vectorStyle;
        physics = physics == null ? MapObjectPhysics.defaultPhysics() : physics;
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
