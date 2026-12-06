package ua.talos.symbology.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record SavedSymbolDto(
        UUID id,
        String name,
        SymbologyStandard standard,
        String sidc20,
        Map<String, String> amplifiers,
        List<String> tags,
        String category,
        String notes,
        UUID ownerId,
        String ownerUsername,
        boolean systemPreset,
        Instant createdAt,
        Instant updatedAt
) {
}
