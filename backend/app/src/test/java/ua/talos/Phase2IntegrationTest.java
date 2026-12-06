package ua.talos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class Phase2IntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4-alpine").asCompatibleSubstituteFor("postgres")
    );

    @DynamicPropertySource
    static void registerStorage(DynamicPropertyRegistry registry) throws Exception {
        Path tempStorage = Files.createTempDirectory("talos-phase2-storage-");
        registry.add("talos.storage.root-dir", () -> tempStorage.toAbsolutePath().toString());
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void symbologyEndToEndSeedValidationCrudAndRbac() throws Exception {
        String adminToken = login("admin", "talos-admin", "WS-01");
        String exconToken = login("excon", "talos-excon", "WS-02");
        String operatorToken = login("operator", "talos-operator", "WS-05");

        // 1. Health reports Phase 2+ loaded modules
        mockMvc.perform(get("/api/v1/system/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loadedModules.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));

        // 2. Seeded UA translations are returned
        MvcResult translationsRes = mockMvc.perform(get("/api/v1/symbology/translations?scope=ENTITY&symbolSet=10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode translations = objectMapper.readTree(translationsRes.getResponse().getContentAsString());
        assertThat(translations.isArray()).isTrue();
        assertThat(translations.size()).isGreaterThanOrEqualTo(15);

        // 3. Seeded 16 system presets are returned
        MvcResult presetsRes = mockMvc.perform(get("/api/v1/symbology/symbols")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode presets = objectMapper.readTree(presetsRes.getResponse().getContentAsString());
        assertThat(presets.size()).isGreaterThanOrEqualTo(16);
        String systemPresetId = "10000000-0000-4000-8000-000000000001";

        // 4. SIDC validation: valid 20-digit code succeeds, invalid returns 400
        mockMvc.perform(get("/api/v1/symbology/validate")
                        .param("sidc", "10031000161211020000")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("10031000161211020000"))
                .andExpect(jsonPath("$.symbolSet").value("10"))
                .andExpect(jsonPath("$.amplifier").value("16"));

        mockMvc.perform(get("/api/v1/symbology/validate")
                        .param("sidc", "10039900161211020000")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SIDC_SYMBOL_SET"));

        mockMvc.perform(get("/api/v1/symbology/validate")
                        .param("sidc", "SHORT")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SIDC"));

        // 5. RBAC on translations upsert (SUB_UNIT_OPERATOR -> 403, EXCON -> 200)
        String translationBody = """
                {"scope":"ENTITY","symbolSet":"10","code":"129999","nameUk":"Тестовий підрозділ","nameEn":"Test Unit","keywordsUk":"тест"}
                """;
        mockMvc.perform(post("/api/v1/symbology/translations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(translationBody))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/symbology/translations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + exconToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(translationBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("129999"));

        // 6. RBAC on system presets: EXCON & SUB_UNIT_OPERATOR cannot modify or delete system presets
        mockMvc.perform(put("/api/v1/symbology/symbols/" + systemPresetId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + exconToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Спроба перезапису"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SYSTEM_PRESET_LOCKED"));

        mockMvc.perform(delete("/api/v1/symbology/symbols/" + systemPresetId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());

        // 7. Create / Update / Delete saved symbol as operator (cannot force systemPreset=true)
        MvcResult createdSymbol = mockMvc.perform(post("/api/v1/symbology/symbols")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Розвідувальна група Альфа",
                                  "standard": "APP6",
                                  "sidc20": "10031000121213000000",
                                  "amplifiers": {"uniqueDesignation": "АЛЬФА-1"},
                                  "tags": ["розвідка", "група"],
                                  "category": "TACTICAL_BLUE",
                                  "notes": "Тестова позначка",
                                  "systemPreset": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sidc20").value("10031000121213000000"))
                .andExpect(jsonPath("$.systemPreset").value(false))
                .andReturn();
        String customSymbolId = objectMapper.readTree(createdSymbol.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(put("/api/v1/symbology/symbols/" + customSymbolId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Розвідувальна група Альфа (Оновлено)",
                                  "amplifiers": {"uniqueDesignation": "АЛЬФА-2", "higherFormation": "1 ОМБ"}
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Розвідувальна група Альфа (Оновлено)"))
                .andExpect(jsonPath("$.amplifiers.uniqueDesignation").value("АЛЬФА-2"));

        mockMvc.perform(delete("/api/v1/symbology/symbols/" + customSymbolId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void assetsEndToEndStarterSeedUploadValidationTexturesPresetsAndRbac() throws Exception {
        String adminToken = login("admin", "talos-admin", "WS-01");
        String operatorToken = login("operator", "talos-operator", "WS-05");

        // 1. Starter models (2) and texture packs (5) are seeded and downloadable
        MvcResult modelsRes = mockMvc.perform(get("/api/v1/assets/models")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode models = objectMapper.readTree(modelsRes.getResponse().getContentAsString());
        assertThat(models.size()).isGreaterThanOrEqualTo(2);

        String starterTankId = null;
        for (JsonNode m : models) {
            if ("VEHICLE".equals(m.get("category").asText()) && m.get("name").asText().contains("Танк")) {
                starterTankId = m.get("id").asText();
                assertThat(m.get("nodeMapping").get("turretNode").asText()).isEqualTo("turret");
                assertThat(m.get("nodeMapping").get("barrelNode").asText()).isEqualTo("barrel");
                assertThat(m.get("hitbox").get("width").asDouble()).isEqualTo(3.6);
            }
        }
        assertThat(starterTankId).isNotNull();

        // Download starter .glb and verify glTF magic bytes (0x67, 0x6C, 0x54, 0x46)
        byte[] tankBytes = mockMvc.perform(get("/api/v1/assets/models/" + starterTankId + "/file")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(tankBytes.length).isGreaterThan(200);
        assertThat(tankBytes[0]).isEqualTo((byte) 0x67);
        assertThat(tankBytes[1]).isEqualTo((byte) 0x6C);
        assertThat(tankBytes[2]).isEqualTo((byte) 0x54);
        assertThat(tankBytes[3]).isEqualTo((byte) 0x46);

        // Verify 5 starter texture packs + downloadable PNG maps + starter presets
        MvcResult texturesRes = mockMvc.perform(get("/api/v1/assets/textures")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode textures = objectMapper.readTree(texturesRes.getResponse().getContentAsString());
        assertThat(textures.size()).isGreaterThanOrEqualTo(5);
        String firstTextureId = textures.get(0).get("id").asText();

        byte[] albedoPng = mockMvc.perform(get("/api/v1/assets/textures/" + firstTextureId + "/maps/albedo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(albedoPng[0]).isEqualTo((byte) 0x89);
        assertThat(albedoPng[1]).isEqualTo((byte) 0x50);

        mockMvc.perform(get("/api/v1/assets/models/" + starterTankId + "/presets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        // 2. RBAC: SUB_UNIT_OPERATOR gets 403 on model upload
        byte[] validCustomGlb = buildMinimalValidGlb();
        MockMultipartFile validGlbFile = new MockMultipartFile(
                "file", "custom_apc.glb", "model/gltf-binary", validCustomGlb
        );
        mockMvc.perform(multipart("/api/v1/assets/models")
                        .file(validGlbFile)
                        .param("name", "Несанкціонована модель")
                        .param("category", "VEHICLE")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());

        // 3. Corrupt GLB magic is rejected with 400
        MockMultipartFile corruptGlbFile = new MockMultipartFile(
                "file", "corrupt.glb", "model/gltf-binary",
                "INVALID_MAGIC_BYTES_PAYLOAD_1234567890".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/v1/assets/models")
                        .file(corruptGlbFile)
                        .param("name", "Битий GLB")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_GLB_MAGIC"));

        // 4. Upload valid custom GLB as ADMIN -> 201
        MvcResult uploadRes = mockMvc.perform(multipart("/api/v1/assets/models")
                        .file(validGlbFile)
                        .param("name", "БТР-4Е Тестовий")
                        .param("category", "VEHICLE")
                        .param("damageState", "INTACT")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("БТР-4Е Тестовий"))
                .andExpect(jsonPath("$.materialSlots[0]").value("hull_mat"))
                .andExpect(jsonPath("$.nodeNames[0]").value("hull_root"))
                .andReturn();
        String customModelId = objectMapper.readTree(uploadRes.getResponse().getContentAsString())
                .get("id").asText();

        // 5. Update nodeMapping, hitbox, scale, pivotY
        mockMvc.perform(patch("/api/v1/assets/models/" + customModelId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scale": 1.25,
                                  "rotationOffsetDeg": 90.0,
                                  "pivotY": 0.15,
                                  "nodeMapping": {
                                    "turretNode": "turret_mod",
                                    "barrelNode": "cannon_30mm",
                                    "rotorNodes": [],
                                    "muzzlePoint": "muzzle_01",
                                    "opticsPoint": "optics_01"
                                  },
                                  "hitbox": {
                                    "width": 2.9,
                                    "length": 7.65,
                                    "height": 2.86,
                                    "centerY": 1.43
                                  },
                                  "tags": ["БТР-4", "колісна"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scale").value(1.25))
                .andExpect(jsonPath("$.pivotY").value(0.15))
                .andExpect(jsonPath("$.nodeMapping.turretNode").value("turret_mod"))
                .andExpect(jsonPath("$.hitbox.length").value(7.65));

        // 6. Upload thumbnail PNG & fetch it
        byte[] samplePng = createTinyPng();
        MockMultipartFile thumbFile = new MockMultipartFile("file", "thumb.png", "image/png", samplePng);
        mockMvc.perform(multipart("/api/v1/assets/models/" + customModelId + "/thumbnail")
                        .file(thumbFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thumbnailUrl").value("/api/v1/assets/models/" + customModelId + "/thumbnail"));

        byte[] downloadedThumb = mockMvc.perform(get("/api/v1/assets/models/" + customModelId + "/thumbnail")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(downloadedThumb).isEqualTo(samplePng);

        // 7. Create custom texture pack & upload thermal PNG map
        MvcResult createTexRes = mockMvc.perform(post("/api/v1/assets/textures")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Тестовий степовий камуфляж",
                                  "description": "Степовий патерн",
                                  "category": "CAMO",
                                  "baseColorHex": "#7c7556",
                                  "roughnessFactor": 0.85,
                                  "metalnessFactor": 0.10,
                                  "thermalHeatLevel": 0.40
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.baseColorHex").value("#7c7556"))
                .andReturn();
        String customTexId = objectMapper.readTree(createTexRes.getResponse().getContentAsString())
                .get("id").asText();

        MockMultipartFile thermalMapFile = new MockMultipartFile("file", "thermal.png", "image/png", samplePng);
        mockMvc.perform(multipart("/api/v1/assets/textures/" + customTexId + "/maps/thermal")
                        .file(thermalMapFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thermalUrl").value("/api/v1/assets/textures/" + customTexId + "/maps/thermal"));

        byte[] downloadedThermal = mockMvc.perform(get("/api/v1/assets/textures/" + customTexId + "/maps/thermal")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(downloadedThermal).isEqualTo(samplePng);

        // 8. Create, update, and delete Material Preset
        MvcResult createPresetRes = mockMvc.perform(post("/api/v1/assets/models/" + customModelId + "/presets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Степ базовий",
                                  "isDefault": true,
                                  "slotOverrides": {
                                    "hull_mat": {
                                      "texturePackId": "%s",
                                      "colorHex": "#7c7556",
                                      "roughness": 0.85,
                                      "metalness": 0.1,
                                      "thermalHeat": 0.4
                                    }
                                  }
                                }
                                """.formatted(customTexId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andExpect(jsonPath("$.slotOverrides.hull_mat.texturePackId").value(customTexId))
                .andReturn();
        String presetId = objectMapper.readTree(createPresetRes.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(put("/api/v1/assets/presets/" + presetId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Степ оновлений",
                                  "isDefault": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Степ оновлений"))
                .andExpect(jsonPath("$.isDefault").value(false));

        mockMvc.perform(delete("/api/v1/assets/presets/" + presetId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        // 9. Clean up custom model and texture pack
        mockMvc.perform(delete("/api/v1/assets/models/" + customModelId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/assets/models/" + customModelId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/assets/textures/" + customTexId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    private String login(String username, String password, String seatCode) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/iam/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s","seatCode":"%s"}
                                """.formatted(username, password, seatCode)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private static byte[] buildMinimalValidGlb() {
        byte[] json = """
                {"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[{"name":"hull_root"}],"materials":[{"name":"hull_mat"}]}
                """.trim().getBytes(StandardCharsets.UTF_8);
        int paddedJsonLen = (json.length + 3) & ~3;
        int totalLen = 12 + 8 + paddedJsonLen;
        ByteBuffer buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0x46546C67); // "glTF"
        buf.putInt(2);
        buf.putInt(totalLen);
        buf.putInt(paddedJsonLen);
        buf.putInt(0x4E4F534A); // "JSON"
        buf.put(json);
        for (int i = json.length; i < paddedJsonLen; i++) {
            buf.put((byte) 0x20);
        }
        return buf.array();
    }

    private static byte[] createTinyPng() throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                img.setRGB(x, y, 0x5D664F);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
