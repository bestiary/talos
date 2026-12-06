package ua.talos.assets.internal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import ua.talos.assets.api.TextureMapSlot;
import ua.talos.shared.api.ResourceNotFoundException;
import ua.talos.shared.api.StorageProperties;
import ua.talos.shared.api.ValidationException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Manages local disk persistence under StorageProperties.assetsDir() with strict path traversal protection
 * and magic-byte validation for 3D models and texture/thumbnail images.
 */
@Service
public class AssetStorageService {

    private static final Logger log = LoggerFactory.getLogger(AssetStorageService.class);

    public static final MediaType MEDIA_GLB = MediaType.parseMediaType("model/gltf-binary");
    public static final MediaType MEDIA_GLTF = MediaType.parseMediaType("model/gltf+json");
    public static final MediaType MEDIA_WEBP = MediaType.parseMediaType("image/webp");
    public static final MediaType MEDIA_KTX2 = MediaType.parseMediaType("image/ktx2");

    private final StorageProperties storageProperties;

    public AssetStorageService(StorageProperties storageProperties) {
        this.storageProperties = storageProperties;
    }

    public String saveModelFile(UUID modelId, String originalFilename, String format, byte[] bytes) {
        String safeBase = sanitizeBaseFilename(originalFilename);
        String ext = "gltf".equalsIgnoreCase(format) ? ".gltf" : ".glb";
        String relativePath = "models/" + modelId + "/" + safeBase + ext;
        writeBytes(relativePath, bytes);
        return relativePath;
    }

    public String saveThumbnail(UUID modelId, byte[] bytes, String previousRelativePath) {
        DetectedImage img = detectAndValidateImage(bytes, false);
        String relativePath = "thumbnails/" + modelId + img.extension();
        writeBytes(relativePath, bytes);
        if (previousRelativePath != null && !previousRelativePath.equals(relativePath)) {
            deleteFileIfExists(previousRelativePath);
        }
        return relativePath;
    }

    public String saveTextureMap(UUID textureId, TextureMapSlot slot, byte[] bytes, String previousRelativePath) {
        DetectedImage img = detectAndValidateImage(bytes, true);
        String relativePath = "textures/" + textureId + "/" + slot.key() + img.extension();
        writeBytes(relativePath, bytes);
        if (previousRelativePath != null && !previousRelativePath.equals(relativePath)) {
            deleteFileIfExists(previousRelativePath);
        }
        return relativePath;
    }

    public LoadedResource loadResource(String relativePath, MediaType fallbackMediaType) {
        if (relativePath == null || relativePath.isBlank()) {
            throw new ResourceNotFoundException("ASSET_FILE_NOT_FOUND", "Requested asset file does not exist");
        }
        Path resolved = resolveSafe(relativePath);
        if (!Files.isRegularFile(resolved)) {
            throw new ResourceNotFoundException("ASSET_FILE_NOT_FOUND", "Asset file not found on disk");
        }
        MediaType mediaType = detectMediaTypeFromPath(relativePath, fallbackMediaType);
        return new LoadedResource(new FileSystemResource(resolved), mediaType);
    }

    public Optional<byte[]> readBytesIfExists(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            return Optional.empty();
        }
        Path resolved = resolveSafe(relativePath);
        if (!Files.isRegularFile(resolved)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(resolved));
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read asset file from local storage: " + relativePath, ex);
        }
    }

    public void deleteModelFiles(UUID modelId, String thumbnailPath) {
        deleteDirectoryIfExists("models/" + modelId);
        if (thumbnailPath != null && !thumbnailPath.isBlank()) {
            deleteFileIfExists(thumbnailPath);
        }
    }

    public void deleteTextureFiles(UUID textureId) {
        deleteDirectoryIfExists("textures/" + textureId);
    }

    public void deleteFileIfExists(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) return;
        try {
            Path resolved = resolveSafe(relativePath);
            Files.deleteIfExists(resolved);
        } catch (Exception ex) {
            log.warn("Failed to delete asset file '{}': {}", relativePath, ex.getMessage());
        }
    }

    public void deleteDirectoryIfExists(String relativeDir) {
        try {
            Path dir = resolveSafe(relativeDir);
            if (!Files.exists(dir)) return;
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ex) {
                        log.warn("Failed to delete path '{}': {}", path, ex.getMessage());
                    }
                });
            }
        } catch (Exception ex) {
            log.warn("Failed to delete asset directory '{}': {}", relativeDir, ex.getMessage());
        }
    }

    public String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    public String sanitizeOriginalFilename(String raw) {
        if (raw == null || raw.isBlank()) {
            return "model.glb";
        }
        if (raw.contains("..") || raw.contains("/") || raw.contains("\\") || raw.indexOf('\0') >= 0) {
            throw new ValidationException("INVALID_FILENAME", "Filename contains forbidden path traversal characters");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 240) {
            trimmed = trimmed.substring(trimmed.length() - 240);
        }
        return trimmed;
    }

    public DetectedImage detectAndValidateImage(byte[] bytes, boolean allowKtx2) {
        if (bytes == null || bytes.length < 12) {
            throw new ValidationException("INVALID_IMAGE_FORMAT", "Image file is empty or too small");
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return new DetectedImage(".png", MediaType.IMAGE_PNG);
        }
        // WebP: RIFF....WEBP
        if (bytes[0] == 0x52 && bytes[1] == 0x49 && bytes[2] == 0x46 && bytes[3] == 0x46
                && bytes[8] == 0x57 && bytes[9] == 0x45 && bytes[10] == 0x42 && bytes[11] == 0x50) {
            return new DetectedImage(".webp", MEDIA_WEBP);
        }
        // JPEG: FF D8 FF
        if (bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8 && bytes[2] == (byte) 0xFF) {
            return new DetectedImage(".jpg", MediaType.IMAGE_JPEG);
        }
        // KTX2: AB 4B 54 58 20 32 30 BB 0D 0A 1A 0A
        if (allowKtx2
                && bytes[0] == (byte) 0xAB && bytes[1] == 0x4B && bytes[2] == 0x54 && bytes[3] == 0x58
                && bytes[4] == 0x20 && bytes[5] == 0x32 && bytes[6] == 0x30 && bytes[7] == (byte) 0xBB
                && bytes[8] == 0x0D && bytes[9] == 0x0A && bytes[10] == 0x1A && bytes[11] == 0x0A) {
            return new DetectedImage(".ktx2", MEDIA_KTX2);
        }
        throw new ValidationException(
                "INVALID_IMAGE_FORMAT",
                allowKtx2
                        ? "Unsupported image format (expected PNG, WebP, JPEG, or KTX2)"
                        : "Unsupported thumbnail format (expected PNG, WebP, or JPEG)"
        );
    }

    private void writeBytes(String relativePath, byte[] bytes) {
        Path resolved = resolveSafe(relativePath);
        try {
            Files.createDirectories(resolved.getParent());
            Files.write(resolved, bytes);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to write asset file to local storage: " + relativePath, ex);
        }
    }

    private Path resolveSafe(String relativePath) {
        if (relativePath == null || relativePath.isBlank()
                || relativePath.contains("..")
                || relativePath.startsWith("/")
                || relativePath.startsWith("\\")
                || relativePath.indexOf('\0') >= 0) {
            throw new ValidationException("INVALID_STORAGE_PATH", "Illegal asset storage path");
        }
        Path root = storageProperties.assetsDir().toAbsolutePath().normalize();
        Path resolved = root.resolve(relativePath).normalize();
        if (!resolved.startsWith(root)) {
            throw new ValidationException("INVALID_STORAGE_PATH", "Path traversal attempt rejected");
        }
        return resolved;
    }

    private static String sanitizeBaseFilename(String filename) {
        String base = filename == null ? "model" : filename.trim();
        int dotIdx = base.lastIndexOf('.');
        if (dotIdx > 0) {
            base = base.substring(0, dotIdx);
        }
        String sanitized = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        sanitized = sanitized.replaceAll("_+", "_").replaceAll("^[_.-]+|[_.-]+$", "");
        if (sanitized.isBlank()) {
            sanitized = "model";
        }
        if (sanitized.length() > 80) {
            sanitized = sanitized.substring(0, 80);
        }
        return sanitized;
    }

    private static MediaType detectMediaTypeFromPath(String path, MediaType fallback) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".glb")) return MEDIA_GLB;
        if (lower.endsWith(".gltf")) return MEDIA_GLTF;
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".webp")) return MEDIA_WEBP;
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return MediaType.IMAGE_JPEG;
        if (lower.endsWith(".ktx2")) return MEDIA_KTX2;
        return fallback;
    }

    public record DetectedImage(String extension, MediaType mediaType) {
    }

    public record LoadedResource(Resource resource, MediaType mediaType) {
    }
}
