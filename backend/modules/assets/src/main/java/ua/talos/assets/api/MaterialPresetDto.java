package ua.talos.assets.api;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record MaterialPresetDto(
        UUID id,
        UUID modelId,
        String name,
        Map<String, SlotMaterialOverride> slotOverrides,
        @JsonProperty("isDefault") boolean isDefault,
        Instant createdAt,
        Instant updatedAt
) {
}
