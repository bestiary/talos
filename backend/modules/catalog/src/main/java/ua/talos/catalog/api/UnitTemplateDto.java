package ua.talos.catalog.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record UnitTemplateDto(
        UUID id,
        String code,
        String name,
        String description,
        UnitCategory category,
        String sidc20,
        Map<String, String> defaultAmplifiers,
        UUID defaultAssetId,
        UUID defaultMaterialId,
        ArmorProfile armor,
        MobilityProfile mobility,
        EquipmentSlots equipment,
        UnitCapabilities capabilities,
        double opticalSignature,
        double thermalSignature,
        double radarCrossSectionM2,
        List<String> tags,
        String createdBy,
        Instant createdAt,
        Instant updatedAt
) {
    public UnitTemplateDto {
        defaultAmplifiers = defaultAmplifiers == null ? Map.of() : Map.copyOf(defaultAmplifiers);
        armor = armor == null ? ArmorProfile.defaultProfile() : armor;
        mobility = mobility == null ? MobilityProfile.defaultProfile() : mobility;
        equipment = equipment == null ? EquipmentSlots.empty() : equipment;
        capabilities = capabilities == null ? UnitCapabilities.empty() : capabilities;
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
