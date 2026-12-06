package ua.talos.gis.api;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.util.UUID;

public record BaseTileSourceDto(
        UUID id,
        String code,
        String name,
        TileSourceKind kind,
        TileSourceCategory category,
        String urlTemplate,
        String attribution,
        int minZoom,
        int maxZoom,
        boolean enabled,
        @JsonAlias("isDefault") boolean defaultSource
) {
    public BaseTileSourceDto {
        attribution = attribution == null ? "" : attribution;
    }
}
