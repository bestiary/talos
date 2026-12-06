package ua.talos.assets.internal.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import ua.talos.assets.api.HitboxSpec;
import ua.talos.shared.api.ValidationException;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Strictly validates .glb (glTF 2.0 binary) and .gltf (glTF 2.0 JSON) payloads and extracts mesh/node/material metadata.
 */
@Component
public class GltfMetadataParser {

    public static final int GLB_MAGIC = 0x46546C67; // ASCII "glTF" in little-endian
    public static final int GLB_CHUNK_JSON = 0x4E4F534A; // ASCII "JSON" in little-endian

    private final ObjectMapper objectMapper;

    public GltfMetadataParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ParsedGltf parseAndValidate(byte[] bytes, String filename) {
        if (bytes == null || bytes.length == 0) {
            throw new ValidationException("EMPTY_MODEL_FILE", "Uploaded 3D model file is empty");
        }
        String lowerName = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        boolean isGlb;
        if (lowerName.endsWith(".glb")) {
            isGlb = true;
        } else if (lowerName.endsWith(".gltf")) {
            isGlb = false;
        } else {
            throw new ValidationException("UNSUPPORTED_MODEL_FORMAT", "Only .glb and .gltf 3D models are supported");
        }

        JsonNode root = isGlb ? parseGlbJson(bytes) : parseGltfJson(bytes);
        if (root == null || !root.isObject() || !root.has("asset") || !root.get("asset").isObject()) {
            throw new ValidationException("INVALID_GLTF_JSON", "glTF JSON must contain a valid 'asset' object");
        }

        List<String> materialSlots = extractMaterialSlots(root);
        List<String> nodeNames = extractNodeNames(root);
        int meshCount = root.has("meshes") && root.get("meshes").isArray() ? root.get("meshes").size() : 0;
        int polygonCount = computePolygonCount(root);
        HitboxSpec estimatedHitbox = estimateHitbox(root);

        return new ParsedGltf(
                isGlb ? "glb" : "gltf",
                meshCount,
                polygonCount,
                materialSlots,
                nodeNames,
                estimatedHitbox
        );
    }

    private JsonNode parseGlbJson(byte[] bytes) {
        if (bytes.length < 20) {
            throw new ValidationException("INVALID_GLB_HEADER", "GLB file is too short to contain a valid header");
        }
        // Strict byte-level magic check: 0x67, 0x6C, 0x54, 0x46 ("glTF")
        if (bytes[0] != 0x67 || bytes[1] != 0x6C || bytes[2] != 0x54 || bytes[3] != 0x46) {
            throw new ValidationException("INVALID_GLB_MAGIC", "Invalid GLB file: missing 'glTF' magic header");
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int magic = buf.getInt(0);
        int version = buf.getInt(4);
        long declaredLength = Integer.toUnsignedLong(buf.getInt(8));
        if (magic != GLB_MAGIC) {
            throw new ValidationException("INVALID_GLB_MAGIC", "Invalid GLB magic header");
        }
        if (version != 2) {
            throw new ValidationException("UNSUPPORTED_GLB_VERSION", "Only glTF 2.0 binary (.glb) is supported, got version " + version);
        }
        if (declaredLength < 20 || declaredLength > bytes.length) {
            throw new ValidationException("INVALID_GLB_LENGTH", "Corrupt GLB header: declared length " + declaredLength + " exceeds actual file size " + bytes.length);
        }

        int jsonChunkLength = buf.getInt(12);
        int jsonChunkType = buf.getInt(16);
        if (jsonChunkType != GLB_CHUNK_JSON) {
            throw new ValidationException("INVALID_GLB_CHUNK", "First GLB chunk must be JSON");
        }
        if (jsonChunkLength <= 0 || 20L + Integer.toUnsignedLong(jsonChunkLength) > bytes.length) {
            throw new ValidationException("INVALID_GLB_CHUNK", "Corrupt GLB JSON chunk length");
        }

        String jsonText = new String(bytes, 20, jsonChunkLength, StandardCharsets.UTF_8).trim();
        try {
            return objectMapper.readTree(jsonText);
        } catch (IOException ex) {
            throw new ValidationException("INVALID_GLB_JSON", "Failed to parse JSON chunk inside GLB: " + ex.getMessage());
        }
    }

    private JsonNode parseGltfJson(byte[] bytes) {
        try {
            return objectMapper.readTree(bytes);
        } catch (IOException ex) {
            throw new ValidationException("INVALID_GLTF_JSON", "Invalid .gltf JSON document: " + ex.getMessage());
        }
    }

    private static List<String> extractMaterialSlots(JsonNode root) {
        Set<String> slots = new LinkedHashSet<>();
        JsonNode materials = root.get("materials");
        if (materials != null && materials.isArray()) {
            for (int i = 0; i < materials.size(); i++) {
                JsonNode mat = materials.get(i);
                String name = mat.has("name") && !mat.get("name").asText("").isBlank()
                        ? mat.get("name").asText().trim()
                        : "material_" + i;
                slots.add(name);
            }
        }
        return new ArrayList<>(slots);
    }

    private static List<String> extractNodeNames(JsonNode root) {
        Set<String> names = new LinkedHashSet<>();
        JsonNode nodes = root.get("nodes");
        if (nodes != null && nodes.isArray()) {
            for (JsonNode node : nodes) {
                if (node.has("name")) {
                    String name = node.get("name").asText("").trim();
                    if (!name.isEmpty()) {
                        names.add(name);
                    }
                }
            }
        }
        return new ArrayList<>(names);
    }

    private static int computePolygonCount(JsonNode root) {
        JsonNode meshes = root.get("meshes");
        JsonNode accessors = root.get("accessors");
        if (meshes == null || !meshes.isArray() || accessors == null || !accessors.isArray()) {
            return 0;
        }
        long totalPolys = 0;
        for (JsonNode mesh : meshes) {
            JsonNode primitives = mesh.get("primitives");
            if (primitives == null || !primitives.isArray()) continue;
            for (JsonNode prim : primitives) {
                int mode = prim.has("mode") ? prim.get("mode").asInt(4) : 4;
                int vertexCount = 0;
                if (prim.has("indices") && prim.get("indices").isInt()) {
                    int idx = prim.get("indices").asInt();
                    if (idx >= 0 && idx < accessors.size()) {
                        vertexCount = accessors.get(idx).path("count").asInt(0);
                    }
                } else if (prim.has("attributes") && prim.get("attributes").has("POSITION")) {
                    int idx = prim.get("attributes").get("POSITION").asInt(-1);
                    if (idx >= 0 && idx < accessors.size()) {
                        vertexCount = accessors.get(idx).path("count").asInt(0);
                    }
                }
                if (mode == 4) { // TRIANGLES
                    totalPolys += vertexCount / 3L;
                } else if (mode == 5 || mode == 6) { // TRIANGLE_STRIP or TRIANGLE_FAN
                    totalPolys += Math.max(0L, vertexCount - 2L);
                }
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, totalPolys);
    }

    private static HitboxSpec estimateHitbox(JsonNode root) {
        JsonNode accessors = root.get("accessors");
        JsonNode meshes = root.get("meshes");
        if (accessors == null || !accessors.isArray() || meshes == null || !meshes.isArray()) {
            return HitboxSpec.defaultSpec();
        }
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        boolean found = false;

        for (JsonNode mesh : meshes) {
            JsonNode primitives = mesh.get("primitives");
            if (primitives == null || !primitives.isArray()) continue;
            for (JsonNode prim : primitives) {
                int posIdx = prim.path("attributes").path("POSITION").asInt(-1);
                if (posIdx < 0 || posIdx >= accessors.size()) continue;
                JsonNode acc = accessors.get(posIdx);
                JsonNode minArr = acc.get("min");
                JsonNode maxArr = acc.get("max");
                if (minArr != null && minArr.isArray() && minArr.size() >= 3
                        && maxArr != null && maxArr.isArray() && maxArr.size() >= 3) {
                    minX = Math.min(minX, minArr.get(0).asDouble());
                    minY = Math.min(minY, minArr.get(1).asDouble());
                    minZ = Math.min(minZ, minArr.get(2).asDouble());
                    maxX = Math.max(maxX, maxArr.get(0).asDouble());
                    maxY = Math.max(maxY, maxArr.get(1).asDouble());
                    maxZ = Math.max(maxZ, maxArr.get(2).asDouble());
                    found = true;
                }
            }
        }
        if (!found) {
            return HitboxSpec.defaultSpec();
        }
        double width = clampPositive(maxX - minX, 2.0);
        double height = clampPositive(maxY - minY, 2.0);
        double length = clampPositive(maxZ - minZ, 4.0);
        double centerY = Math.round(((minY + maxY) * 0.5) * 1000.0) / 1000.0;
        return new HitboxSpec(round3(width), round3(length), round3(height), centerY);
    }

    private static double clampPositive(double val, double fallback) {
        if (!Double.isFinite(val) || val <= 0.01) {
            return fallback;
        }
        return Math.min(500.0, val);
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    public record ParsedGltf(
            String format,
            int meshCount,
            int polygonCount,
            List<String> materialSlots,
            List<String> nodeNames,
            HitboxSpec estimatedHitbox
    ) {
    }
}
