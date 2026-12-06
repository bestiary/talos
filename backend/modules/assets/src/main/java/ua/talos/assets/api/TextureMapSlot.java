package ua.talos.assets.api;

import ua.talos.shared.api.ValidationException;

import java.util.Locale;

public enum TextureMapSlot {
    ALBEDO("albedo"),
    NORMAL("normal"),
    ROUGHNESS_METALNESS("roughness_metalness"),
    THERMAL("thermal");

    private final String key;

    TextureMapSlot(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }

    public static TextureMapSlot fromPathSegment(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ValidationException("INVALID_TEXTURE_SLOT", "Texture map slot must not be blank");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return switch (normalized) {
            case "albedo" -> ALBEDO;
            case "normal" -> NORMAL;
            case "roughness_metalness" -> ROUGHNESS_METALNESS;
            case "thermal" -> THERMAL;
            default -> throw new ValidationException(
                    "INVALID_TEXTURE_SLOT",
                    "Unsupported texture map slot '" + raw + "' (expected: albedo, normal, roughness_metalness, thermal)"
            );
        };
    }
}
