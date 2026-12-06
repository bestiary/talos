package ua.talos.assets.internal.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.talos.assets.api.HitboxSpec;
import ua.talos.assets.api.MaterialPresetDto;
import ua.talos.assets.api.NodeMapping;
import ua.talos.assets.api.SlotMaterialOverride;
import ua.talos.assets.api.TextureMapSlot;
import ua.talos.assets.internal.web.AssetsController;
import ua.talos.shared.api.StorageProperties;
import ua.talos.shared.api.ValidationException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GlbBuilderAndParserTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final GltfMetadataParser parser = new GltfMetadataParser(objectMapper);

    @Test
    void starterTankGlbIsSpecCompliantAndContainsExpectedNodesAndMaterials() {
        byte[] glb = GlbBuilder.buildStarterTank(objectMapper);

        assertThat(glb.length).isGreaterThan(500);
        assertThat(glb[0]).isEqualTo((byte) 0x67); // 'g'
        assertThat(glb[1]).isEqualTo((byte) 0x6C); // 'l'
        assertThat(glb[2]).isEqualTo((byte) 0x54); // 'T'
        assertThat(glb[3]).isEqualTo((byte) 0x46); // 'F'

        GltfMetadataParser.ParsedGltf parsed = parser.parseAndValidate(glb, "starter_mbt_tank.glb");
        assertThat(parsed.format()).isEqualTo("glb");
        assertThat(parsed.meshCount()).isGreaterThanOrEqualTo(6);
        assertThat(parsed.polygonCount()).isGreaterThan(50);
        assertThat(parsed.materialSlots()).containsExactly("armor_primary", "tracks_dark", "engine_bay");
        assertThat(parsed.nodeNames()).contains(
                "hull", "engine_bay", "tracks_left", "tracks_right",
                "turret", "barrel", "muzzlePoint", "opticsPoint"
        );
    }

    @Test
    void starterQuadcopterGlbIsSpecCompliantAndContainsExpectedNodes() {
        byte[] glb = GlbBuilder.buildStarterQuadcopter(objectMapper);

        GltfMetadataParser.ParsedGltf parsed = parser.parseAndValidate(glb, "starter_quadcopter_uav.glb");
        assertThat(parsed.format()).isEqualTo("glb");
        assertThat(parsed.meshCount()).isGreaterThanOrEqualTo(3);
        assertThat(parsed.polygonCount()).isGreaterThan(50);
        assertThat(parsed.materialSlots()).containsExactly("armor_primary", "tracks_dark", "engine_bay");
        assertThat(parsed.nodeNames()).contains(
                "airframe", "opticsPoint", "rotor_fl", "rotor_fr", "rotor_rl", "rotor_rr"
        );
    }

    @Test
    void rejectsCorruptGlbAndInvalidGltfAndPathTraversal(@TempDir Path tempDir) {
        byte[] corruptGlb = "NOT_A_GLB_FILE_PAYLOAD_1234567890".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> parser.parseAndValidate(corruptGlb, "corrupt.glb"))
                .isInstanceOf(ValidationException.class);

        byte[] missingAssetGltf = "{\"scenes\":[]}".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> parser.parseAndValidate(missingAssetGltf, "bad.gltf"))
                .isInstanceOf(ValidationException.class);

        byte[] validGltf = "{\"asset\":{\"version\":\"2.0\"}}".getBytes(StandardCharsets.UTF_8);
        GltfMetadataParser.ParsedGltf parsedGltf = parser.parseAndValidate(validGltf, "minimal.gltf");
        assertThat(parsedGltf.format()).isEqualTo("gltf");

        AssetStorageService storage = new AssetStorageService(new StorageProperties(tempDir));
        assertThatThrownBy(() -> storage.sanitizeOriginalFilename("../../etc/passwd.glb"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> storage.detectAndValidateImage("not an image at all".getBytes(StandardCharsets.UTF_8), true))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void proceduralTexturesGenerateValidPngHeaders(@TempDir Path tempDir) {
        AssetStorageService storage = new AssetStorageService(new StorageProperties(tempDir));
        byte[] mm14 = ProceduralTextureGenerator.generateMm14PixelCamoPng();
        byte[] thermal = ProceduralTextureGenerator.generateThermalMaskPng(0.25, 0.80, 42L);
        byte[] thumb = ProceduralTextureGenerator.generateStarterThumbnailPng(true);

        assertThat(storage.detectAndValidateImage(mm14, true).extension()).isEqualTo(".png");
        assertThat(storage.detectAndValidateImage(thermal, true).extension()).isEqualTo(".png");
        assertThat(storage.detectAndValidateImage(thumb, false).extension()).isEqualTo(".png");
        assertThat(TextureMapSlot.fromPathSegment("roughness_metalness")).isEqualTo(TextureMapSlot.ROUGHNESS_METALNESS);
        assertThat(TextureMapSlot.fromPathSegment("THERMAL")).isEqualTo(TextureMapSlot.THERMAL);
    }

    @Test
    void jacksonRoundTripsDtosAndJsonbRecordsCleanly() throws Exception {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

        UUID texId = UUID.randomUUID();
        MaterialPresetDto preset = new MaterialPresetDto(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "MM-14",
                Map.of("armor_primary", new SlotMaterialOverride(texId, "#5d664f", 0.8, 0.1, 0.35)),
                true,
                Instant.now(),
                Instant.now()
        );
        JsonNode json = mapper.readTree(mapper.writeValueAsString(preset));
        assertThat(json.has("isDefault")).isTrue();
        assertThat(json.get("isDefault").asBoolean()).isTrue();
        assertThat(json.get("slotOverrides").get("armor_primary").get("texturePackId").asText()).isEqualTo(texId.toString());

        AssetsController.CreatePresetRequest req1 = mapper.readValue(
                "{\"name\":\"Camo\",\"isDefault\":true,\"slotOverrides\":{}}",
                AssetsController.CreatePresetRequest.class
        );
        assertThat(req1.isDefault()).isTrue();

        NodeMapping nm = mapper.readValue("{\"turretNode\":\"turret\"}", NodeMapping.class);
        assertThat(nm.turretNode()).isEqualTo("turret");
        assertThat(nm.rotorNodes()).isEmpty();

        HitboxSpec hb = mapper.readValue("{\"width\":3.6,\"length\":6.9,\"height\":2.3,\"centerY\":1.15}", HitboxSpec.class);
        assertThat(hb.width()).isEqualTo(3.6);
        assertThat(hb.centerY()).isEqualTo(1.15);
    }
}
