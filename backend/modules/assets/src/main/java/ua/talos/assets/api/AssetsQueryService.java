package ua.talos.assets.api;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Public interface exposed by the assets module to catalog, gis-terrain, and scenario.
 */
public interface AssetsQueryService {

    Optional<ModelAssetDto> findModelById(UUID id);

    Optional<TexturePackDto> findTexturePackById(UUID id);

    Optional<MaterialPresetDto> findMaterialPresetById(UUID id);

    List<MaterialPresetDto> listPresetsForModel(UUID modelId);

    List<ModelAssetDto> listAllModels();

    List<TexturePackDto> listAllTexturePacks();

    Optional<byte[]> readModelBytes(UUID modelId);

    Optional<byte[]> readTextureMapBytes(UUID texturePackId, TextureMapSlot slot);

    ModelAssetDto upsertModelFromPack(
            UUID id,
            String name,
            AssetCategory category,
            DamageState damageState,
            String originalFilename,
            byte[] glbBytes,
            double scale,
            double rotationOffsetDeg,
            double pivotY,
            NodeMapping nodeMapping,
            HitboxSpec hitbox,
            List<String> tags
    );

    TexturePackDto upsertTexturePackFromPack(
            UUID id,
            String name,
            String description,
            TextureCategory category,
            String baseColorHex,
            double roughnessFactor,
            double metalnessFactor,
            double thermalHeatLevel,
            Map<TextureMapSlot, byte[]> mapBytes
    );

    MaterialPresetDto upsertPresetFromPack(
            UUID id,
            UUID modelId,
            String name,
            Map<String, SlotMaterialOverride> slotOverrides,
            boolean defaultPreset
    );
}
