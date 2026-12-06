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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class Phase3IntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4-alpine").asCompatibleSubstituteFor("postgres")
    );

    @DynamicPropertySource
    static void registerStorage(DynamicPropertyRegistry registry) throws Exception {
        Path tempStorage = Files.createTempDirectory("talos-phase3-storage-");
        registry.add("talos.storage.root-dir", () -> tempStorage.toAbsolutePath().toString());
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void catalogEndToEndSeedStarterAssetLinkCrudValidationPackRoundTripAndRbac() throws Exception {
        String adminToken = login("admin", "talos-admin", "WS-01");
        String operatorToken = login("operator", "talos-operator", "WS-05");

        // 1. Health reports Phase 3+ loaded modules including catalog
        mockMvc.perform(get("/api/v1/system/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loadedModules.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$.loadedModules", org.hamcrest.Matchers.hasItem("catalog")));

        // 2. Seeded counts match starter pack (13 ammo, 12 weapons, 9 sensors, 5 comms, 4 ew, 15 units, 15 map objects incl. V3 building archetypes)
        mockMvc.perform(get("/api/v1/catalog/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ammoCount").value(13))
                .andExpect(jsonPath("$.weaponCount").value(12))
                .andExpect(jsonPath("$.sensorCount").value(9))
                .andExpect(jsonPath("$.commsCount").value(5))
                .andExpect(jsonPath("$.ewCount").value(4))
                .andExpect(jsonPath("$.unitTemplateCount").value(15))
                .andExpect(jsonPath("$.mapObjectTemplateCount").value(15));

        // 3. Starter unit templates auto-linked to starter .glb models & default material presets
        MvcResult unitsRes = mockMvc.perform(get("/api/v1/catalog/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode units = objectMapper.readTree(unitsRes.getResponse().getContentAsString());

        String tankAssetId = null;
        String tankMaterialId = null;
        String uavReconAssetId = null;
        String uavFpvAssetId = null;
        for (JsonNode u : units) {
            String code = u.get("code").asText();
            if ("UNIT-MBT-T64BV".equals(code)) {
                tankAssetId = u.get("defaultAssetId").asText(null);
                tankMaterialId = u.get("defaultMaterialId").asText(null);
            } else if ("UNIT-UAV-RECON".equals(code)) {
                uavReconAssetId = u.get("defaultAssetId").asText(null);
            } else if ("UNIT-UAV-FPV".equals(code)) {
                uavFpvAssetId = u.get("defaultAssetId").asText(null);
            }
        }
        assertThat(tankAssetId).isNotBlank();
        assertThat(tankMaterialId).isNotBlank();
        assertThat(uavReconAssetId).isNotBlank();
        assertThat(uavFpvAssetId).isEqualTo(uavReconAssetId);

        // 4. RBAC: SUB_UNIT_OPERATOR gets 403 on create / import
        String customAmmoBody = """
                {
                  "code": "AMMO-CUSTOM-105",
                  "name": "105мм БОПС Тестовий",
                  "description": "Кастомний боєприпас для тесту",
                  "caliberMm": 105.0,
                  "ammoType": "APFSDS",
                  "muzzleVelocityMs": 1475.0,
                  "weightKg": 18.6,
                  "penetrationCurve": [
                    {"distanceM": 500, "rhaMm": 440},
                    {"distanceM": 2000, "rhaMm": 390}
                  ],
                  "blastRadiusM": 1.0,
                  "fragRadiusM": 2.5,
                  "smokeDurationSec": 0,
                  "smokeRadiusM": 0,
                  "damageHp": 250,
                  "nonLethal": false,
                  "tags": ["105мм", "кастом"]
                }
                """;
        mockMvc.perform(post("/api/v1/catalog/ammo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customAmmoBody))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/catalog/import/json")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packName":"forbidden-import","ammo":[]}
                                """))
                .andExpect(status().isForbidden());

        MockMultipartFile dummyPack = new MockMultipartFile("file", "test.talos-pack.zip", "application/zip", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/v1/catalog/packs/import")
                        .file(dummyPack)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());

        // 5. Create / Update / Delete custom ammo as ADMIN
        MvcResult createdAmmoRes = mockMvc.perform(post("/api/v1/catalog/ammo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customAmmoBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("AMMO-CUSTOM-105"))
                .andReturn();
        String customAmmoId = objectMapper.readTree(createdAmmoRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/v1/catalog/ammo/" + customAmmoId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customAmmoBody.replace("105мм БОПС Тестовий", "105мм БОПС Оновлений")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("105мм БОПС Оновлений"));

        // 6. Create custom weapon referencing custom ammo
        String customWeaponBody = """
                {
                  "code": "WPN-CUSTOM-L7",
                  "name": "105мм Нарізна гармата L7",
                  "description": "Кастомна танкова гармата",
                  "category": "TANK_GUN",
                  "guidanceType": "LASER",
                  "compatibleAmmoIds": ["%s"],
                  "minRangeM": 50,
                  "effectiveRangeM": 2400,
                  "maxRangeM": 4000,
                  "rateOfFireRpm": 9,
                  "burstSize": 1,
                  "reloadTimeSec": 6.5,
                  "cepM": 1.1,
                  "stabilized": true,
                  "indirectFire": false,
                  "projectileFlightSpeedMs": 1450,
                  "tags": ["105мм", "L7"]
                }
                """.formatted(customAmmoId);
        MvcResult createdWeaponRes = mockMvc.perform(post("/api/v1/catalog/weapons")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customWeaponBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("WPN-CUSTOM-L7"))
                .andReturn();
        String customWeaponId = objectMapper.readTree(createdWeaponRes.getResponse().getContentAsString()).get("id").asText();

        // 7. Unit template validation: invalid SIDC20 -> 400, invalid defaultAssetId -> 404, valid -> 201
        mockMvc.perform(post("/api/v1/catalog/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildCustomUnitJson("UNIT-BAD-SIDC", "INVALID_SIDC", tankAssetId, tankMaterialId, customWeaponId, customAmmoId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SIDC"));

        mockMvc.perform(post("/api/v1/catalog/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildCustomUnitJson("UNIT-BAD-ASSET", "10031500331202000000", UUID.randomUUID().toString(), null, customWeaponId, customAmmoId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_NOT_FOUND"));

        MvcResult createdUnitRes = mockMvc.perform(post("/api/v1/catalog/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildCustomUnitJson("UNIT-CUSTOM-LEO1", "10031500331202000000", tankAssetId, tankMaterialId, customWeaponId, customAmmoId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("UNIT-CUSTOM-LEO1"))
                .andExpect(jsonPath("$.defaultAssetId").value(tankAssetId))
                .andReturn();
        String customUnitId = objectMapper.readTree(createdUnitRes.getResponse().getContentAsString()).get("id").asText();

        // 8. Export .talos-pack.zip (includeAssets=true) & verify contents
        byte[] exportedZip = mockMvc.perform(get("/api/v1/catalog/packs/export")
                        .param("includeAssets", "true")
                        .param("packName", "phase3-roundtrip")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        List<String> zipEntries = listZipEntries(exportedZip);
        assertThat(zipEntries).contains("manifest.json");
        assertThat(zipEntries).anyMatch(name -> name.startsWith("assets/models/") && name.endsWith(".glb"));
        assertThat(zipEntries).anyMatch(name -> name.startsWith("assets/textures/") && name.endsWith(".png"));

        // 9. Delete the custom unit template, verify 404, then re-import the exported .talos-pack.zip and verify restoration!
        mockMvc.perform(delete("/api/v1/catalog/units/" + customUnitId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/catalog/units/" + customUnitId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        MockMultipartFile packFile = new MockMultipartFile(
                "file", "phase3-roundtrip.talos-pack.zip", "application/zip", exportedZip
        );
        mockMvc.perform(multipart("/api/v1/catalog/packs/import")
                        .file(packFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packName").value("phase3-roundtrip"))
                .andExpect(jsonPath("$.modelsImported").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.unitTemplatesUpserted").value(16));

        // Restored with preserved UUID and asset reference!
        mockMvc.perform(get("/api/v1/catalog/units/" + customUnitId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("UNIT-CUSTOM-LEO1"))
                .andExpect(jsonPath("$.defaultAssetId").value(tankAssetId));

        // 10. Zip Slip archive is rejected with 400
        byte[] zipSlipBytes = buildZipSlipArchive();
        MockMultipartFile evilPack = new MockMultipartFile("file", "evil.talos-pack.zip", "application/zip", zipSlipBytes);
        mockMvc.perform(multipart("/api/v1/catalog/packs/import")
                        .file(evilPack)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ZIP_SLIP_DETECTED"));

        // 11. Clean up custom entities
        mockMvc.perform(delete("/api/v1/catalog/units/" + customUnitId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/catalog/weapons/" + customWeaponId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/catalog/ammo/" + customAmmoId)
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

    private static String buildCustomUnitJson(
            String code, String sidc20, String assetId, String materialId, String weaponId, String ammoId
    ) {
        String assetJson = assetId == null ? "null" : "\"" + assetId + "\"";
        String matJson = materialId == null ? "null" : "\"" + materialId + "\"";
        return """
                {
                  "code": "%s",
                  "name": "ОБТ Leopard 1A5 (Тест)",
                  "description": "Кастомний шаблон ОБТ для інтеграційного тесту",
                  "category": "ARMOR",
                  "sidc20": "%s",
                  "defaultAmplifiers": {"type": "Leopard 1A5"},
                  "defaultAssetId": %s,
                  "defaultMaterialId": %s,
                  "armor": {
                    "frontKeMm": 180, "sideKeMm": 60, "rearKeMm": 35, "topKeMm": 25,
                    "frontCeMm": 220, "sideCeMm": 75, "rearCeMm": 40, "topCeMm": 30,
                    "hasEra": false, "hasAps": false, "crewCount": 4, "maxHp": 420,
                    "criticalModules": ["engine", "tracks", "gun"]
                  },
                  "mobility": {
                    "domain": "TRACKED", "maxSpeedRoadKmh": 65, "maxSpeedOffroadKmh": 45,
                    "maxSlopeDeg": 30, "rangeKm": 600, "enduranceMin": 480, "maxAltitudeM": 0, "amphibious": false
                  },
                  "equipment": {
                    "weapons": [
                      {
                        "weaponId": "%s",
                        "mountLabel": "Башта 105мм",
                        "ammoLoadout": [{"ammoId": "%s", "count": 42}]
                      }
                    ],
                    "sensors": [],
                    "commsIds": [],
                    "ewIds": []
                  },
                  "capabilities": {
                    "troopCapacity": 0, "cargoAmmoKg": 0, "cargoFuelL": 0, "medevacSlots": 0,
                    "canLayMines": false, "canClearMines": false, "canInspectDrg": false,
                    "canDetain": false, "canDeploySensors": false, "canTrackFootprints": false,
                    "civilianDisguiseCapable": false
                  },
                  "opticalSignature": 0.82,
                  "thermalSignature": 0.88,
                  "radarCrossSectionM2": 13.5,
                  "tags": ["Leopard", "105мм", "тест"]
                }
                """.formatted(code, sidc20, assetJson, matJson, weaponId, ammoId);
    }

    private static List<String> listZipEntries(byte[] zipBytes) throws Exception {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                names.add(e.getName());
                zis.closeEntry();
            }
        }
        return names;
    }

    private static byte[] buildZipSlipArchive() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry("../escape.txt"));
            zos.write("nope".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        return baos.toByteArray();
    }
}
