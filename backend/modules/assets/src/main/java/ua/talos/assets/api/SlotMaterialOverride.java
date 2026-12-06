package ua.talos.assets.api;

import java.util.UUID;

/**
 * Per-material-slot PBR & FLIR thermal override inside a MaterialPreset.
 */
public record SlotMaterialOverride(
        UUID texturePackId,
        String colorHex,
        Double roughness,
        Double metalness,
        Double thermalHeat
) {
}
