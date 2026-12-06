package ua.talos.catalog.internal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.talos.assets.api.AssetCategory;
import ua.talos.assets.api.DamageState;
import ua.talos.assets.api.HitboxSpec;
import ua.talos.assets.api.MaterialPresetDto;
import ua.talos.assets.api.ModelAssetDto;
import ua.talos.assets.api.NodeMapping;
import ua.talos.assets.api.SlotMaterialOverride;
import ua.talos.assets.api.TextureCategory;
import ua.talos.assets.api.TextureMapSlot;
import ua.talos.assets.api.TexturePackDto;
import ua.talos.catalog.api.AmmoDefDto;
import ua.talos.catalog.api.AmmoType;
import ua.talos.catalog.api.ArmorProfile;
import ua.talos.catalog.api.CatalogJsonImportPayload;
import ua.talos.catalog.api.EquipmentSlots;
import ua.talos.catalog.api.MobilityProfile;
import ua.talos.catalog.api.PackImportReportDto;
import ua.talos.catalog.api.UnitCapabilities;
import ua.talos.catalog.api.UnitCategory;
import ua.talos.catalog.api.UnitTemplateDto;
import ua.talos.shared.api.AuditLogRequestedEvent;
import ua.talos.shared.api.ValidationException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogPackServiceTest {

    private InMemoryCatalogTestHarness harness;
    private CatalogPackService packService;

    @BeforeEach
    void setUp() {
        harness = new InMemoryCatalogTestHarness();
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        packService = new CatalogPackService(
                harness.catalogService,
                harness.assetsQueryService,
                objectMapper,
                event -> {
                    if (event instanceof AuditLogRequestedEvent audit) {
                        harness.auditEvents.add(audit);
                    }
                }
        );
    }

    @Test
    void rejectsZipSlipAndPathTraversalEntries() throws Exception {
        byte[] maliciousZip = buildZip(Map.of(
                "../evil.txt", "pwned".getBytes(StandardCharsets.UTF_8),
                "manifest.json", "{}".getBytes(StandardCharsets.UTF_8)
        ));
        assertThatThrownBy(() -> packService.importPack(maliciousZip, "127.0.0.1"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Path traversal");

        byte[] absZip = buildZip(Map.of(
                "/etc/passwd", "root".getBytes(StandardCharsets.UTF_8)
        ));
        assertThatThrownBy(() -> packService.importPack(absZip, "127.0.0.1"))
                .isInstanceOf(ValidationException.class);

        assertThatThrownBy(() -> CatalogPackService.validateAndNormalizeZipEntryName("assets\\models\\bad.glb"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> CatalogPackService.validateAndNormalizeZipEntryName("C:evil.glb"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void exportAndReimportRoundTripRestoresDeletedUnitAndAssets() throws Exception {
        UUID modelId = UUID.randomUUID();
        UUID texId = UUID.randomUUID();
        UUID presetId = UUID.randomUUID();

        byte[] fakeGlb = new byte[]{0x67, 0x6C, 0x54, 0x46, 2, 0, 0, 0};
        byte[] fakePng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

        harness.assetsQueryService.putTexture(
                new TexturePackDto(
                        texId, "MM14", "Camo", TextureCategory.CAMO,
                        "/api/v1/assets/textures/" + texId + "/maps/albedo", null, null, null,
                        "#5d664f", 0.8, 0.1, 0.3, "system", Instant.now(), Instant.now()
                ),
                Map.of(TextureMapSlot.ALBEDO, fakePng)
        );
        harness.assetsQueryService.putModel(
                new ModelAssetDto(
                        modelId, "IFV Model", AssetCategory.VEHICLE, DamageState.INTACT,
                        "ifv.glb", fakeGlb.length, "sha", "/api/v1/assets/models/" + modelId + "/file", null,
                        200, 2, List.of("hull"), List.of("root"),
                        1.0, 0.0, 0.0, NodeMapping.empty(), HitboxSpec.defaultSpec(),
                        null, null, null, List.of("ifv"), "system", Instant.now(), Instant.now()
                ),
                fakeGlb
        );
        harness.assetsQueryService.putPreset(new MaterialPresetDto(
                presetId, modelId, "MM14 Preset",
                Map.of("hull", new SlotMaterialOverride(texId, "#5d664f", 0.8, 0.1, 0.3)),
                true, Instant.now(), Instant.now()
        ));

        AmmoDefDto createdAmmo = harness.catalogService.createAmmo(new AmmoDefDto(
                null, "AMMO-PACK-1", "Тест снаряд", null, 30, AmmoType.HE,
                960, 0.4, List.of(), 3, 12, 0, 0, 50, false, List.of(), null, null
        ), "127.0.0.1");

        UnitTemplateDto createdUnit = harness.catalogService.createUnit(new UnitTemplateDto(
                null, "UNIT-PACK-1", "Тест БМП", null, UnitCategory.MECHANIZED,
                "10031500331201000000", Map.of(), modelId, presetId,
                ArmorProfile.defaultProfile(), MobilityProfile.defaultProfile(),
                EquipmentSlots.empty(), UnitCapabilities.empty(),
                0.7, 0.7, 9.0, List.of(), null, null, null
        ), "127.0.0.1");

        // Export pack with assets
        byte[] zipBytes = packService.exportPack(true, "unit-test-pack");
        List<String> entries = listZipEntries(zipBytes);
        assertThat(entries).contains(
                "manifest.json",
                "assets/models/" + modelId + "/ifv.glb",
                "assets/textures/" + texId + "/albedo.png"
        );

        // Delete unit & clear in-memory assets to simulate clean target server
        harness.catalogService.deleteUnit(createdUnit.id(), "127.0.0.1");
        harness.assetsQueryService.models.clear();
        harness.assetsQueryService.modelBytes.clear();
        harness.assetsQueryService.textures.clear();
        harness.assetsQueryService.textureBytes.clear();
        harness.assetsQueryService.presets.clear();
        assertThat(harness.catalogService.findUnitTemplateById(createdUnit.id())).isEmpty();

        // Import exported pack back -> restores models, textures, presets, and deleted unit with preserved UUID!
        PackImportReportDto report = packService.importPack(zipBytes, "127.0.0.1");
        assertThat(report.packName()).isEqualTo("unit-test-pack");
        assertThat(report.modelsImported()).isEqualTo(1);
        assertThat(report.texturePacksImported()).isEqualTo(1);
        assertThat(report.materialPresetsImported()).isEqualTo(1);
        assertThat(report.ammoUpserted()).isEqualTo(1);
        assertThat(report.unitTemplatesUpserted()).isEqualTo(1);
        assertThat(report.warnings()).isEmpty();

        assertThat(harness.catalogService.findUnitTemplateById(createdUnit.id())).isPresent();
        assertThat(harness.catalogService.findAmmoById(createdAmmo.id())).isPresent();
        assertThat(harness.assetsQueryService.readModelBytes(modelId)).contains(fakeGlb);
        assertThat(harness.assetsQueryService.readTextureMapBytes(texId, TextureMapSlot.ALBEDO)).contains(fakePng);
        assertThat(harness.auditEvents).extracting(AuditLogRequestedEvent::action).contains("CATALOG_PACK_IMPORTED");
    }

    @Test
    void importJsonUpsertsSubsetByCode() {
        CatalogJsonImportPayload payload = new CatalogJsonImportPayload(
                "custom-ttx",
                List.of(new AmmoDefDto(
                        null, "AMMO-JSON-1", "152мм ОФ", null, 152, AmmoType.HE,
                        655, 43.5, List.of(), 14, 60, 0, 0, 320, false, List.of("152мм"), null, null
                )),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of()
        );

        PackImportReportDto report = packService.importJson(payload, "127.0.0.1");
        assertThat(report.ammoUpserted()).isEqualTo(1);
        assertThat(harness.catalogService.listAmmo(null, "AMMO-JSON-1")).hasSize(1);
        assertThat(harness.auditEvents).extracting(AuditLogRequestedEvent::action).contains("CATALOG_JSON_IMPORTED");
    }

    private static byte[] buildZip(Map<String, byte[]> files) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue());
                zos.closeEntry();
            }
        }
        return baos.toByteArray();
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
}
