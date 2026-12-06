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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class Phase4IntegrationTest {

    private static final String STARTER_MAP_ID = "41000000-0000-4000-8000-000000000001";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4-alpine").asCompatibleSubstituteFor("postgres")
    );

    @DynamicPropertySource
    static void registerStorage(DynamicPropertyRegistry registry) throws Exception {
        Path tempStorage = Files.createTempDirectory("talos-phase4-storage-");
        registry.add("talos.storage.root-dir", () -> tempStorage.toAbsolutePath().toString());
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void gisEndToEndStarterMapTileProxyExtractionBrushesObjectsGeomathematicsAndRbac() throws Exception {
        String adminToken = login("admin", "talos-admin", "WS-01");
        String operatorToken = login("operator", "talos-operator", "WS-05");

        // 1. Health reports Phase 4 version and 6 loaded modules including gis-terrain
        mockMvc.perform(get("/api/v1/system/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("0.4.0-phase4"))
                .andExpect(jsonPath("$.loadedModules.length()").value(6))
                .andExpect(jsonPath("$.loadedModules", hasItem("gis-terrain")));

        // 2. Seeded 6 default base tile sources
        mockMvc.perform(get("/api/v1/gis/sources")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6));

        // 3. Starter map "Яворівський рубіж (Стартова карта)" seeded with PostGIS bbox, LODs, 11 objects, 6 patches
        mockMvc.perform(get("/api/v1/gis/maps/" + STARTER_MAP_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Яворівський рубіж (Стартова карта)"))
                .andExpect(jsonPath("$.scalePreset").value("TACTICAL"))
                .andExpect(jsonPath("$.utmSrid").value(32634))
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.demGridCols").value(129))
                .andExpect(jsonPath("$.objectCount").value(greaterThanOrEqualTo(10)))
                .andExpect(jsonPath("$.patchCount").value(6));

        // Heightmap LOD 1 returns valid downsampled float grid
        MvcResult hmRes = mockMvc.perform(get("/api/v1/gis/maps/" + STARTER_MAP_ID + "/heightmap")
                        .param("lod", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lod").value(1))
                .andExpect(jsonPath("$.cols").value(65))
                .andExpect(jsonPath("$.rows").value(65))
                .andReturn();
        JsonNode hmJson = objectMapper.readTree(hmRes.getResponse().getContentAsString());
        assertThat(hmJson.get("elevations").size()).isEqualTo(65 * 65);

        // Starter patches include WATER, FOREST, SWAMP, ROAD, MINEFIELD, KSS
        MvcResult patchesRes = mockMvc.perform(get("/api/v1/gis/maps/" + STARTER_MAP_ID + "/patches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn();
        String patchesStr = patchesRes.getResponse().getContentAsString();
        assertThat(patchesStr).contains("WATER", "FOREST", "SWAMP", "ROAD", "MINEFIELD", "KSS");

        // 4. Tile proxy offline fallback returns valid PNG + X-Talos-Cache header; archive import caches & yields HIT
        byte[] offlineTile = mockMvc.perform(get("/api/v1/gis/tiles/offline-test-src/10/578/347")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Talos-Cache", "OFFLINE_FALLBACK"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(offlineTile[0]).isEqualTo((byte) 0x89);
        assertThat(offlineTile[1]).isEqualTo((byte) 0x50);

        byte[] tileZip = buildTileArchiveZip("10/578/347.png", createTinyPng());
        MockMultipartFile tileArchive = new MockMultipartFile("file", "tiles.zip", "application/zip", tileZip);
        mockMvc.perform(multipart("/api/v1/gis/tiles/import-archive")
                        .file(tileArchive)
                        .param("sourceCode", "offline-test-src")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tilesImported").value(1));

        mockMvc.perform(get("/api/v1/gis/tiles/offline-test-src/10/578/347")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Talos-Cache", "HIT"));

        // 5. Server-side geomathematics on starter map as SUB_UNIT_OPERATOR (allowed for all roles!)
        mockMvc.perform(get("/api/v1/gis/maps/" + STARTER_MAP_ID + "/elevation")
                        .param("lon", "23.5200")
                        .param("lat", "50.0335")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elevationM").isNumber())
                .andExpect(jsonPath("$.surfaceType").value("KSS"));

        mockMvc.perform(post("/api/v1/gis/maps/" + STARTER_MAP_ID + "/analysis/los")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fromLon": 23.5040, "fromLat": 50.0275, "fromHeightM": 20.0,
                                  "toLon": 23.5200, "toLat": 50.0040, "toHeightM": 3.0,
                                  "samples": 64
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.distanceM").isNumber())
                .andExpect(jsonPath("$.profile.length()").value(65));

        mockMvc.perform(post("/api/v1/gis/maps/" + STARTER_MAP_ID + "/analysis/viewshed")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "observerLon": 23.5040, "observerLat": 50.0275,
                                  "observerHeightM": 20.0, "targetHeightM": 2.0,
                                  "radiusM": 1800.0, "radialRays": 36, "rings": 12
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCellCount").value(432))
                .andExpect(jsonPath("$.visibleGeojson.type").value("FeatureCollection"));

        mockMvc.perform(post("/api/v1/gis/maps/" + STARTER_MAP_ID + "/analysis/radio-horizon")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fromLon": 23.5040, "fromLat": 50.0275, "fromAntennaM": 20.0,
                                  "toLon": 23.5200, "toLat": 50.0225, "toAntennaM": 6.0,
                                  "frequencyMhz": 150.0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.radioHorizonM").isNumber());

        // Path across river uses the starter road bridge!
        mockMvc.perform(post("/api/v1/gis/maps/" + STARTER_MAP_ID + "/analysis/path")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fromLon": 23.5200, "fromLat": 49.9920,
                                  "toLon": 23.5200, "toLat": 50.0240,
                                  "mobilityDomain": "WHEELED",
                                  "vehicleWeightTons": 18.0,
                                  "avoidMinefields": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reachable").value(true))
                .andExpect(jsonPath("$.crossesMinefield").value(false))
                .andExpect(jsonPath("$.usedBridgeNames", hasItem("Автомобільний міст «Західний»")))
                .andExpect(jsonPath("$.geojson.type").value("LineString"));

        // 6. RBAC: SUB_UNIT_OPERATOR gets 403 on map creation, terrain brush, object/patch mutations
        mockMvc.perform(post("/api/v1/gis/maps/extract")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Заборонена карта",
                                  "minLon": 24.0, "minLat": 49.8, "maxLon": 24.05, "maxLat": 49.84,
                                  "offlineMode": true, "synchronous": true
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/gis/maps/" + STARTER_MAP_ID + "/terrain/brush")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"op": "RAISE", "lon": 23.52, "lat": 50.01, "radiusM": 100, "strengthM": 5}
                                """))
                .andExpect(status().isForbidden());

        // 7. Create custom map (offline synthetic synchronous mode), import GeoJSON, sculpt brush, add & override object
        MvcResult createMapRes = mockMvc.perform(post("/api/v1/gis/maps/extract")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Тестова ділянка (Офлайн)",
                                  "description": "Створена для інтеграційного тесту Фази 4",
                                  "minLon": 24.00, "minLat": 49.80, "maxLon": 24.04, "maxLat": 49.83,
                                  "demGridSize": 65,
                                  "offlineMode": true,
                                  "synchronous": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.demGridCols").value(65))
                .andReturn();
        String customMapId = objectMapper.readTree(createMapRes.getResponse().getContentAsString()).get("id").asText();

        // Sample elevation before & after RAISE brush
        double beforeElev = objectMapper.readTree(
                mockMvc.perform(get("/api/v1/gis/maps/" + customMapId + "/elevation")
                                .param("lon", "24.02").param("lat", "49.815")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString()
        ).get("elevationM").asDouble();

        mockMvc.perform(post("/api/v1/gis/maps/" + customMapId + "/terrain/brush")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"op": "RAISE", "lon": 24.02, "lat": 49.815, "radiusM": 250.0, "strengthM": 18.0}
                                """))
                .andExpect(status().isOk());

        double afterElev = objectMapper.readTree(
                mockMvc.perform(get("/api/v1/gis/maps/" + customMapId + "/elevation")
                                .param("lon", "24.02").param("lat", "49.815")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString()
        ).get("elevationM").asDouble();
        assertThat(afterElev).isGreaterThan(beforeElev + 12.0);

        // Import GeoJSON FeatureCollection (1 Point + 1 Polygon)
        mockMvc.perform(post("/api/v1/gis/maps/" + customMapId + "/import/geojson")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "FeatureCollection",
                                  "features": [
                                    {
                                      "type": "Feature",
                                      "properties": {"name": "Імпортований ВОП"},
                                      "geometry": {"type": "Point", "coordinates": [24.021, 49.816]}
                                    },
                                    {
                                      "type": "Feature",
                                      "properties": {"name": "Зона лісу GeoJSON", "surfaceType": "FOREST"},
                                      "geometry": {
                                        "type": "Polygon",
                                        "coordinates": [[[24.01,49.81],[24.018,49.81],[24.018,49.818],[24.01,49.818],[24.01,49.81]]]
                                      }
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectsCreated").value(1))
                .andExpect(jsonPath("$.patchesCreated").value(1));

        // Add & update MapObject with valid SIDC & 3D starter model asset override
        String bldgTemplateId = "36000000-0000-4000-8000-000000000001";
        String starterModelId = "20000000-0000-4000-8000-000000000001";

        // Invalid SIDC rejected with 400
        mockMvc.perform(post("/api/v1/gis/maps/" + customMapId + "/objects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "templateId": "%s",
                                  "name": "Битий SIDC",
                                  "lon": 24.02, "lat": 49.815,
                                  "overrideSidc": "BAD"
                                }
                                """.formatted(bldgTemplateId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SIDC"));

        // Missing model asset rejected with 404
        mockMvc.perform(post("/api/v1/gis/maps/" + customMapId + "/objects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "templateId": "%s",
                                  "name": "Битий 3D асет",
                                  "lon": 24.02, "lat": 49.815,
                                  "overrideAssetId": "%s"
                                }
                                """.formatted(bldgTemplateId, UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_NOT_FOUND"));

        // Valid MapObject with SIDC + 3D model + height override
        MvcResult objRes = mockMvc.perform(post("/api/v1/gis/maps/" + customMapId + "/objects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "templateId": "%s",
                                  "name": "Кастомний командний пункт",
                                  "lon": 24.025, "lat": 49.815,
                                  "rotationDeg": 45.0, "scale": 1.2,
                                  "overrideAssetId": "%s",
                                  "overrideSidc": "10032000001112000000",
                                  "overrideProps": {"heightM": 16.0}
                                }
                                """.formatted(bldgTemplateId, starterModelId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overrideAssetId").value(starterModelId))
                .andExpect(jsonPath("$.overrideSidc").value("10032000001112000000"))
                .andReturn();
        String objId = objectMapper.readTree(objRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(patch("/api/v1/gis/maps/" + customMapId + "/objects/" + objId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "КП Оновлений", "rotationDeg": 90.0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("КП Оновлений"))
                .andExpect(jsonPath("$.rotationDeg").value(90.0));

        // Clean up custom map
        mockMvc.perform(delete("/api/v1/gis/maps/" + customMapId)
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

    private static byte[] createTinyPng() throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                img.setRGB(x, y, 0x3A4048);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static byte[] buildTileArchiveZip(String entryName, byte[] png) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry(entryName));
            zos.write(png);
            zos.closeEntry();
        }
        return baos.toByteArray();
    }
}
