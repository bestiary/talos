package ua.talos.assets.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ModelAssetDto(
        UUID id,
        String name,
        AssetCategory category,
        DamageState damageState,
        String originalFilename,
        long fileSizeBytes,
        String sha256,
        String fileUrl,
        String thumbnailUrl,
        int polygonCount,
        int meshCount,
        List<String> materialSlots,
        List<String> nodeNames,
        double scale,
        double rotationOffsetDeg,
        double pivotY,
        NodeMapping nodeMapping,
        HitboxSpec hitbox,
        UUID intactAssetId,
        UUID damagedAssetId,
        UUID destroyedAssetId,
        List<String> tags,
        String createdBy,
        Instant createdAt,
        Instant updatedAt
) {
}
