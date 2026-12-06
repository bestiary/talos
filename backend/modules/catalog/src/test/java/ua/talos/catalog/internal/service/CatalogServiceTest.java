package ua.talos.catalog.internal.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.talos.assets.api.AssetCategory;
import ua.talos.assets.api.DamageState;
import ua.talos.assets.api.HitboxSpec;
import ua.talos.assets.api.MaterialPresetDto;
import ua.talos.assets.api.ModelAssetDto;
import ua.talos.assets.api.NodeMapping;
import ua.talos.catalog.api.AmmoDefDto;
import ua.talos.catalog.api.AmmoType;
import ua.talos.catalog.api.ArmorProfile;
import ua.talos.catalog.api.EquipmentSlots;
import ua.talos.catalog.api.GuidanceType;
import ua.talos.catalog.api.MapObjectCategory;
import ua.talos.catalog.api.MapObjectPhysics;
import ua.talos.catalog.api.MapObjectTemplateDto;
import ua.talos.catalog.api.MobilityProfile;
import ua.talos.catalog.api.PenetrationPoint;
import ua.talos.catalog.api.UnitCapabilities;
import ua.talos.catalog.api.UnitCategory;
import ua.talos.catalog.api.UnitTemplateDto;
import ua.talos.catalog.api.VectorStyle;
import ua.talos.catalog.api.WeaponCategory;
import ua.talos.catalog.api.WeaponDefDto;
import ua.talos.shared.api.ConflictException;
import ua.talos.shared.api.ResourceNotFoundException;
import ua.talos.shared.api.ValidationException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogServiceTest {

    private InMemoryCatalogTestHarness harness;
    private CatalogService service;

    @BeforeEach
    void setUp() {
        harness = new InMemoryCatalogTestHarness();
        service = harness.catalogService;
    }

    @Test
    void createAmmoSortsPenetrationCurveAndEmitsAudit() {
        AmmoDefDto input = new AmmoDefDto(
                null, "AMMO-TEST-1", "105мм БОПС", "Тестовий снаряд", 105.0, AmmoType.APFSDS,
                1480, 18.5,
                List.of(new PenetrationPoint(2000, 380), new PenetrationPoint(500, 440)),
                1.0, 2.0, 0, 0, 240, false, List.of("105мм", "тест"), null, null
        );

        AmmoDefDto created = service.createAmmo(input, "127.0.0.1");
        assertThat(created.id()).isNotNull();
        assertThat(created.code()).isEqualTo("AMMO-TEST-1");
        assertThat(created.penetrationCurve()).extracting(PenetrationPoint::distanceM).containsExactly(500.0, 2000.0);
        assertThat(harness.auditEvents).extracting(e -> e.action()).containsExactly("CATALOG_AMMO_CREATED");
    }

    @Test
    void createAmmoRejectsDuplicateCode() {
        AmmoDefDto input = new AmmoDefDto(
                null, "AMMO-DUP", "Дублікат", null, 30, AmmoType.HE,
                900, 0.4, List.of(), 2, 10, 0, 0, 40, false, List.of(), null, null
        );
        service.createAmmo(input, "127.0.0.1");

        assertThatThrownBy(() -> service.createAmmo(input, "127.0.0.1"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void createWeaponRejectsInvalidRangeOrdering() {
        WeaponDefDto input = new WeaponDefDto(
                null, "WPN-BAD-RANGE", "Помилкова дальність", null,
                WeaponCategory.AUTOCANNON, GuidanceType.OPTICAL, List.of(),
                500, 2000, 1500, 100, 1, 5, 2, false, false, 800, List.of(), null, null
        );

        assertThatThrownBy(() -> service.createWeapon(input, "127.0.0.1"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void createUnitValidatesSidcAndAssetAndMaterialPresetLinks() {
        UUID modelId = UUID.randomUUID();
        UUID otherModelId = UUID.randomUUID();
        UUID presetId = UUID.randomUUID();
        UUID mismatchedPresetId = UUID.randomUUID();

        harness.assetsQueryService.putModel(sampleModel(modelId), new byte[]{1, 2, 3, 4});
        harness.assetsQueryService.putPreset(new MaterialPresetDto(
                presetId, modelId, "ММ-14", Map.of(), true, Instant.now(), Instant.now()
        ));
        harness.assetsQueryService.putPreset(new MaterialPresetDto(
                mismatchedPresetId, otherModelId, "Чужий пресет", Map.of(), false, Instant.now(), Instant.now()
        ));

        // 1. Valid unit creation succeeds
        UnitTemplateDto validUnit = sampleUnit("UNIT-VALID-1", "10031500331202000000", modelId, presetId);
        UnitTemplateDto created = service.createUnit(validUnit, "127.0.0.1");
        assertThat(created.sidc20()).isEqualTo("10031500331202000000");
        assertThat(created.defaultAssetId()).isEqualTo(modelId);
        assertThat(created.defaultMaterialId()).isEqualTo(presetId);

        // 2. Invalid SIDC rejected with ValidationException
        UnitTemplateDto badSidc = sampleUnit("UNIT-BAD-SIDC", "NOT-A-VALID-SIDC", null, null);
        assertThatThrownBy(() -> service.createUnit(badSidc, "127.0.0.1"))
                .isInstanceOf(ValidationException.class);

        // 3. Unknown defaultAssetId rejected with ResourceNotFoundException
        UnitTemplateDto missingAsset = sampleUnit("UNIT-NO-ASSET", "10031500331202000000", UUID.randomUUID(), null);
        assertThatThrownBy(() -> service.createUnit(missingAsset, "127.0.0.1"))
                .isInstanceOf(ResourceNotFoundException.class);

        // 4. Preset belonging to a different model rejected with ValidationException
        UnitTemplateDto mismatched = sampleUnit("UNIT-MISMATCH", "10031500331202000000", modelId, mismatchedPresetId);
        assertThatThrownBy(() -> service.createUnit(mismatched, "127.0.0.1"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void createMapObjectAllowsBlankSidcAndRejectsInvalidNonBlankSidc() {
        MapObjectTemplateDto noSidc = new MapObjectTemplateDto(
                null, "MAPOBJ-TEST-1", "Тестова споруда", null,
                MapObjectCategory.BUILDING, "   ", VectorStyle.defaultStyle(),
                null, null, MapObjectPhysics.defaultPhysics(), List.of(), null, null, null
        );
        MapObjectTemplateDto saved = service.createMapObject(noSidc, "127.0.0.1");
        assertThat(saved.sidc20()).isNull();

        MapObjectTemplateDto badSidc = new MapObjectTemplateDto(
                null, "MAPOBJ-TEST-2", "Помилковий SIDC", null,
                MapObjectCategory.CHECKPOINT, "12345", VectorStyle.defaultStyle(),
                null, null, MapObjectPhysics.defaultPhysics(), List.of(), null, null, null
        );
        assertThatThrownBy(() -> service.createMapObject(badSidc, "127.0.0.1"))
                .isInstanceOf(ValidationException.class);
    }

    private static UnitTemplateDto sampleUnit(String code, String sidc20, UUID assetId, UUID materialId) {
        return new UnitTemplateDto(
                null, code, "Тестовий танк", "Опис", UnitCategory.ARMOR, sidc20,
                Map.of("type", "ОБТ"), assetId, materialId,
                ArmorProfile.defaultProfile(), MobilityProfile.defaultProfile(),
                EquipmentSlots.empty(), UnitCapabilities.empty(),
                0.7, 0.8, 12.0, List.of("тест"), null, null, null
        );
    }

    private static ModelAssetDto sampleModel(UUID id) {
        return new ModelAssetDto(
                id, "Test Tank", AssetCategory.VEHICLE, DamageState.INTACT,
                "tank.glb", 1024, "abcd", "/api/v1/assets/models/" + id + "/file", null,
                100, 1, List.of("hull"), List.of("root"),
                1.0, 0.0, 0.0, NodeMapping.empty(), HitboxSpec.defaultSpec(),
                null, null, null, List.of(), "system", Instant.now(), Instant.now()
        );
    }
}
