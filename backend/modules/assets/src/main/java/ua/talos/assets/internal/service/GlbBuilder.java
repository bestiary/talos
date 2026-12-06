package ua.talos.assets.internal.service;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java binary glTF 2.0 (.glb) generator for TALOS starter 3D assets.
 * Builds spec-compliant meshes with flat normals, UVs, PBR materials, and hierarchical named nodes.
 */
public final class GlbBuilder {

    private static final int COMPONENT_UNSIGNED_SHORT = 5123;
    private static final int COMPONENT_FLOAT = 5126;
    private static final int TARGET_ARRAY_BUFFER = 34962;
    private static final int TARGET_ELEMENT_ARRAY_BUFFER = 34963;

    private final ByteArrayOutputStream binStream = new ByteArrayOutputStream();
    private final List<Map<String, Object>> bufferViews = new ArrayList<>();
    private final List<Map<String, Object>> accessors = new ArrayList<>();
    private final List<Map<String, Object>> materials = new ArrayList<>();
    private final List<Map<String, Object>> meshes = new ArrayList<>();
    private final List<Map<String, Object>> nodes = new ArrayList<>();
    private final List<Integer> rootNodes = new ArrayList<>();

    public record BoxPart(
            float cx,
            float cy,
            float cz,
            float sx,
            float sy,
            float sz,
            float yawDeg,
            int materialIndex
    ) {
        public BoxPart(float cx, float cy, float cz, float sx, float sy, float sz, int materialIndex) {
            this(cx, cy, cz, sx, sy, sz, 0f, materialIndex);
        }
    }

    public int addMaterial(String name, float r, float g, float b, float roughness, float metalness) {
        Map<String, Object> pbr = new LinkedHashMap<>();
        pbr.put("baseColorFactor", List.of(r, g, b, 1.0f));
        pbr.put("roughnessFactor", roughness);
        pbr.put("metallicFactor", metalness);

        Map<String, Object> mat = new LinkedHashMap<>();
        mat.put("name", name);
        mat.put("pbrMetallicRoughness", pbr);

        int idx = materials.size();
        materials.add(mat);
        return idx;
    }

    public int addBoxMesh(String meshName, List<BoxPart> parts) {
        List<Map<String, Object>> primitives = new ArrayList<>();
        for (BoxPart part : parts) {
            primitives.add(buildBoxPrimitive(part));
        }
        Map<String, Object> mesh = new LinkedHashMap<>();
        mesh.put("name", meshName);
        mesh.put("primitives", primitives);
        int idx = meshes.size();
        meshes.add(mesh);
        return idx;
    }

    public int addNode(String name, Integer meshIndex, float[] translation, List<Integer> children, boolean root) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("name", name);
        if (meshIndex != null) {
            node.put("mesh", meshIndex);
        }
        if (translation != null && translation.length == 3) {
            node.put("translation", List.of(translation[0], translation[1], translation[2]));
        }
        if (children != null && !children.isEmpty()) {
            node.put("children", new ArrayList<>(children));
        }
        int idx = nodes.size();
        nodes.add(node);
        if (root) {
            rootNodes.add(idx);
        }
        return idx;
    }

    public byte[] build(ObjectMapper objectMapper) {
        try {
            padTo4(binStream, (byte) 0x00);
            byte[] binBytes = binStream.toByteArray();

            Map<String, Object> root = new LinkedHashMap<>();
            root.put("asset", Map.of("version", "2.0", "generator", "TALOS-GlbBuilder-1.0"));
            root.put("scene", 0);
            root.put("scenes", List.of(Map.of("name", "Scene", "nodes", rootNodes)));
            root.put("nodes", nodes);
            root.put("materials", materials);
            root.put("meshes", meshes);
            root.put("accessors", accessors);
            root.put("bufferViews", bufferViews);
            root.put("buffers", List.of(Map.of("byteLength", binBytes.length)));

            byte[] rawJson = objectMapper.writeValueAsString(root).getBytes(StandardCharsets.UTF_8);
            int jsonPaddedLen = align4(rawJson.length);
            int binPaddedLen = align4(binBytes.length);

            int totalLength = 12 + 8 + jsonPaddedLen + 8 + binPaddedLen;
            ByteBuffer glb = ByteBuffer.allocate(totalLength).order(ByteOrder.LITTLE_ENDIAN);

            // 12-byte GLB header
            glb.putInt(GltfMetadataParser.GLB_MAGIC);
            glb.putInt(2);
            glb.putInt(totalLength);

            // Chunk 0: JSON
            glb.putInt(jsonPaddedLen);
            glb.putInt(GltfMetadataParser.GLB_CHUNK_JSON);
            glb.put(rawJson);
            for (int i = rawJson.length; i < jsonPaddedLen; i++) {
                glb.put((byte) 0x20); // space padding per glTF 2.0 spec
            }

            // Chunk 1: BIN
            glb.putInt(binPaddedLen);
            glb.putInt(0x004E4942); // "BIN\0"
            glb.put(binBytes);
            for (int i = binBytes.length; i < binPaddedLen; i++) {
                glb.put((byte) 0x00);
            }

            return glb.array();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to serialize starter GLB asset", ex);
        }
    }

    private Map<String, Object> buildBoxPrimitive(BoxPart box) {
        float hx = box.sx() * 0.5f;
        float hy = box.sy() * 0.5f;
        float hz = box.sz() * 0.5f;

        float[][] localPos = {
                // +Z front
                {-hx, -hy, hz}, {hx, -hy, hz}, {hx, hy, hz}, {-hx, hy, hz},
                // -Z back
                {hx, -hy, -hz}, {-hx, -hy, -hz}, {-hx, hy, -hz}, {hx, hy, -hz},
                // +X right
                {hx, -hy, hz}, {hx, -hy, -hz}, {hx, hy, -hz}, {hx, hy, hz},
                // -X left
                {-hx, -hy, -hz}, {-hx, -hy, hz}, {-hx, hy, hz}, {-hx, hy, -hz},
                // +Y top
                {-hx, hy, hz}, {hx, hy, hz}, {hx, hy, -hz}, {-hx, hy, -hz},
                // -Y bottom
                {-hx, -hy, -hz}, {hx, -hy, -hz}, {hx, -hy, hz}, {-hx, -hy, hz}
        };

        float[][] localNormals = {
                {0, 0, 1}, {0, 0, 1}, {0, 0, 1}, {0, 0, 1},
                {0, 0, -1}, {0, 0, -1}, {0, 0, -1}, {0, 0, -1},
                {1, 0, 0}, {1, 0, 0}, {1, 0, 0}, {1, 0, 0},
                {-1, 0, 0}, {-1, 0, 0}, {-1, 0, 0}, {-1, 0, 0},
                {0, 1, 0}, {0, 1, 0}, {0, 1, 0}, {0, 1, 0},
                {0, -1, 0}, {0, -1, 0}, {0, -1, 0}, {0, -1, 0}
        };

        float[] uvs = new float[24 * 2];
        for (int face = 0; face < 6; face++) {
            int base = face * 8;
            uvs[base] = 0f;     uvs[base + 1] = 0f;
            uvs[base + 2] = 1f; uvs[base + 3] = 0f;
            uvs[base + 4] = 1f; uvs[base + 5] = 1f;
            uvs[base + 6] = 0f; uvs[base + 7] = 1f;
        }

        double rad = Math.toRadians(box.yawDeg());
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);

        float[] positions = new float[24 * 3];
        float[] normals = new float[24 * 3];
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;

        for (int i = 0; i < 24; i++) {
            float lx = localPos[i][0];
            float ly = localPos[i][1];
            float lz = localPos[i][2];

            float rx = lx * cos + lz * sin + box.cx();
            float ry = ly + box.cy();
            float rz = -lx * sin + lz * cos + box.cz();

            positions[i * 3] = rx;
            positions[i * 3 + 1] = ry;
            positions[i * 3 + 2] = rz;

            minX = Math.min(minX, rx);
            minY = Math.min(minY, ry);
            minZ = Math.min(minZ, rz);
            maxX = Math.max(maxX, rx);
            maxY = Math.max(maxY, ry);
            maxZ = Math.max(maxZ, rz);

            float nx = localNormals[i][0];
            float ny = localNormals[i][1];
            float nz = localNormals[i][2];
            normals[i * 3] = nx * cos + nz * sin;
            normals[i * 3 + 1] = ny;
            normals[i * 3 + 2] = -nx * sin + nz * cos;
        }

        short[] indices = new short[36];
        for (int face = 0; face < 6; face++) {
            short v0 = (short) (face * 4);
            int idx = face * 6;
            indices[idx] = v0;
            indices[idx + 1] = (short) (v0 + 1);
            indices[idx + 2] = (short) (v0 + 2);
            indices[idx + 3] = v0;
            indices[idx + 4] = (short) (v0 + 2);
            indices[idx + 5] = (short) (v0 + 3);
        }

        int posAccessor = writeFloatAccessor(positions, 24, "VEC3", TARGET_ARRAY_BUFFER,
                List.of(minX, minY, minZ), List.of(maxX, maxY, maxZ));
        int normAccessor = writeFloatAccessor(normals, 24, "VEC3", TARGET_ARRAY_BUFFER, null, null);
        int uvAccessor = writeFloatAccessor(uvs, 24, "VEC2", TARGET_ARRAY_BUFFER, null, null);
        int idxAccessor = writeShortIndicesAccessor(indices);

        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("POSITION", posAccessor);
        attrs.put("NORMAL", normAccessor);
        attrs.put("TEXCOORD_0", uvAccessor);

        Map<String, Object> primitive = new LinkedHashMap<>();
        primitive.put("attributes", attrs);
        primitive.put("indices", idxAccessor);
        primitive.put("material", box.materialIndex());
        primitive.put("mode", 4); // TRIANGLES
        return primitive;
    }

    private int writeFloatAccessor(
            float[] values,
            int count,
            String type,
            int target,
            List<Float> min,
            List<Float> max
    ) {
        padTo4(binStream, (byte) 0x00);
        int byteOffset = binStream.size();
        ByteBuffer buf = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : values) {
            buf.putFloat(v);
        }
        binStream.writeBytes(buf.array());

        int bvIdx = bufferViews.size();
        Map<String, Object> bv = new LinkedHashMap<>();
        bv.put("buffer", 0);
        bv.put("byteOffset", byteOffset);
        bv.put("byteLength", values.length * 4);
        bv.put("target", target);
        bufferViews.add(bv);

        int accIdx = accessors.size();
        Map<String, Object> acc = new LinkedHashMap<>();
        acc.put("bufferView", bvIdx);
        acc.put("componentType", COMPONENT_FLOAT);
        acc.put("count", count);
        acc.put("type", type);
        if (min != null) acc.put("min", min);
        if (max != null) acc.put("max", max);
        accessors.add(acc);
        return accIdx;
    }

    private int writeShortIndicesAccessor(short[] indices) {
        padTo4(binStream, (byte) 0x00);
        int byteOffset = binStream.size();
        ByteBuffer buf = ByteBuffer.allocate(indices.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (short s : indices) {
            buf.putShort(s);
        }
        binStream.writeBytes(buf.array());

        int bvIdx = bufferViews.size();
        Map<String, Object> bv = new LinkedHashMap<>();
        bv.put("buffer", 0);
        bv.put("byteOffset", byteOffset);
        bv.put("byteLength", indices.length * 2);
        bv.put("target", TARGET_ELEMENT_ARRAY_BUFFER);
        bufferViews.add(bv);

        int accIdx = accessors.size();
        Map<String, Object> acc = new LinkedHashMap<>();
        acc.put("bufferView", bvIdx);
        acc.put("componentType", COMPONENT_UNSIGNED_SHORT);
        acc.put("count", indices.length);
        acc.put("type", "SCALAR");
        acc.put("min", List.of(0));
        acc.put("max", List.of(23));
        accessors.add(acc);
        return accIdx;
    }

    private static int align4(int value) {
        return (value + 3) & ~3;
    }

    private static void padTo4(ByteArrayOutputStream out, byte pad) {
        while ((out.size() & 3) != 0) {
            out.write(pad);
        }
    }

    /**
     * Generates the starter Main Battle Tank (.glb) with hierarchical nodes:
     * hull -> [engine_bay, tracks_left, tracks_right, turret -> [barrel -> [muzzlePoint], opticsPoint]].
     */
    public static byte[] buildStarterTank(ObjectMapper objectMapper) {
        GlbBuilder b = new GlbBuilder();
        int matArmor = b.addMaterial("armor_primary", 0.36f, 0.40f, 0.31f, 0.80f, 0.14f);
        int matTracks = b.addMaterial("tracks_dark", 0.16f, 0.17f, 0.18f, 0.88f, 0.35f);
        int matEngine = b.addMaterial("engine_bay", 0.24f, 0.27f, 0.23f, 0.68f, 0.42f);

        int hullMesh = b.addBoxMesh("hull_mesh", List.of(
                new BoxPart(0f, 0.95f, 0f, 2.40f, 0.90f, 6.20f, matArmor),
                new BoxPart(0f, 0.86f, 3.15f, 2.34f, 0.46f, 0.62f, matArmor)
        ));
        int engineMesh = b.addBoxMesh("engine_bay_mesh", List.of(
                new BoxPart(0f, 0f, 0f, 2.10f, 0.24f, 1.90f, matEngine)
        ));
        int trackMesh = b.addBoxMesh("track_mesh", List.of(
                new BoxPart(0f, 0f, 0f, 0.68f, 1.10f, 6.60f, matTracks)
        ));
        int turretMesh = b.addBoxMesh("turret_mesh", List.of(
                new BoxPart(0f, 0.34f, -0.15f, 2.42f, 0.68f, 3.00f, matArmor),
                new BoxPart(-0.55f, 0.78f, -0.45f, 0.64f, 0.20f, 0.64f, matArmor)
        ));
        int barrelMesh = b.addBoxMesh("barrel_mesh", List.of(
                new BoxPart(0f, 0f, 1.85f, 0.18f, 0.18f, 3.70f, matArmor),
                new BoxPart(0f, 0f, 1.45f, 0.26f, 0.26f, 0.56f, matEngine)
        ));
        int opticsMesh = b.addBoxMesh("optics_mesh", List.of(
                new BoxPart(0f, 0f, 0f, 0.24f, 0.22f, 0.28f, matTracks)
        ));

        // Build bottom-up so child indices exist before parent nodes reference them
        int muzzleNode = b.addNode("muzzlePoint", null, new float[]{0f, 0f, 3.70f}, null, false);
        int barrelNode = b.addNode("barrel", barrelMesh, new float[]{0f, 0.36f, 1.30f}, List.of(muzzleNode), false);
        int opticsNode = b.addNode("opticsPoint", opticsMesh, new float[]{0.65f, 0.78f, 0.55f}, null, false);
        int turretNode = b.addNode("turret", turretMesh, new float[]{0f, 1.45f, 0.30f}, List.of(barrelNode, opticsNode), false);
        int engineNode = b.addNode("engine_bay", engineMesh, new float[]{0f, 1.48f, -2.00f}, null, false);
        int tracksLeftNode = b.addNode("tracks_left", trackMesh, new float[]{-1.46f, 0.55f, 0f}, null, false);
        int tracksRightNode = b.addNode("tracks_right", trackMesh, new float[]{1.46f, 0.55f, 0f}, null, false);
        b.addNode("hull", hullMesh, new float[]{0f, 0f, 0f},
                List.of(engineNode, tracksLeftNode, tracksRightNode, turretNode), true);

        return b.build(objectMapper);
    }

    /**
     * Generates the starter Quadcopter UAV (.glb) with hierarchical nodes:
     * airframe -> [opticsPoint, rotor_fl, rotor_fr, rotor_rl, rotor_rr].
     */
    public static byte[] buildStarterQuadcopter(ObjectMapper objectMapper) {
        GlbBuilder b = new GlbBuilder();
        int matArmor = b.addMaterial("armor_primary", 0.82f, 0.84f, 0.86f, 0.58f, 0.18f);
        int matTracks = b.addMaterial("tracks_dark", 0.15f, 0.16f, 0.18f, 0.65f, 0.25f);
        int matEngine = b.addMaterial("engine_bay", 0.28f, 0.30f, 0.33f, 0.52f, 0.45f);

        int airframeMesh = b.addBoxMesh("airframe_mesh", List.of(
                // Central fuselage & battery
                new BoxPart(0f, 0.145f, 0f, 0.18f, 0.068f, 0.26f, matArmor),
                new BoxPart(0f, 0.195f, -0.02f, 0.12f, 0.036f, 0.16f, matEngine),
                // Diagonal X-frame booms
                new BoxPart(0f, 0.155f, 0f, 0.68f, 0.020f, 0.024f, 45f, matEngine),
                new BoxPart(0f, 0.155f, 0f, 0.68f, 0.020f, 0.024f, -45f, matEngine),
                // Four motor bells
                new BoxPart(-0.24f, 0.172f, 0.24f, 0.044f, 0.032f, 0.044f, matEngine),
                new BoxPart(0.24f, 0.172f, 0.24f, 0.044f, 0.032f, 0.044f, matEngine),
                new BoxPart(-0.24f, 0.172f, -0.24f, 0.044f, 0.032f, 0.044f, matEngine),
                new BoxPart(0.24f, 0.172f, -0.24f, 0.044f, 0.032f, 0.044f, matEngine),
                // Landing skids
                new BoxPart(-0.10f, 0.012f, 0f, 0.018f, 0.024f, 0.26f, matTracks),
                new BoxPart(0.10f, 0.012f, 0f, 0.018f, 0.024f, 0.26f, matTracks),
                new BoxPart(-0.10f, 0.070f, 0f, 0.016f, 0.100f, 0.024f, matTracks),
                new BoxPart(0.10f, 0.070f, 0f, 0.016f, 0.100f, 0.024f, matTracks)
        ));
        int gimbalMesh = b.addBoxMesh("optics_mesh", List.of(
                new BoxPart(0f, 0f, 0f, 0.068f, 0.068f, 0.074f, matTracks)
        ));
        int rotorMesh = b.addBoxMesh("rotor_mesh", List.of(
                new BoxPart(0f, 0f, 0f, 0.22f, 0.008f, 0.026f, matTracks),
                new BoxPart(0f, 0.004f, 0f, 0.026f, 0.016f, 0.026f, matEngine)
        ));

        int opticsNode = b.addNode("opticsPoint", gimbalMesh, new float[]{0f, 0.085f, 0.135f}, null, false);
        int rotorFl = b.addNode("rotor_fl", rotorMesh, new float[]{-0.24f, 0.195f, 0.24f}, null, false);
        int rotorFr = b.addNode("rotor_fr", rotorMesh, new float[]{0.24f, 0.195f, 0.24f}, null, false);
        int rotorRl = b.addNode("rotor_rl", rotorMesh, new float[]{-0.24f, 0.195f, -0.24f}, null, false);
        int rotorRr = b.addNode("rotor_rr", rotorMesh, new float[]{0.24f, 0.195f, -0.24f}, null, false);
        b.addNode("airframe", airframeMesh, new float[]{0f, 0f, 0f},
                List.of(opticsNode, rotorFl, rotorFr, rotorRl, rotorRr), true);

        return b.build(objectMapper);
    }
}
