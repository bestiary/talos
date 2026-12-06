package ua.talos.assets.internal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.assets.api.AssetCategory;
import ua.talos.assets.api.DamageState;
import ua.talos.assets.api.HitboxSpec;
import ua.talos.assets.api.NodeMapping;
import ua.talos.assets.api.SlotMaterialOverride;
import ua.talos.assets.api.TextureCategory;
import ua.talos.assets.api.TextureMapSlot;
import ua.talos.assets.internal.persistence.MaterialPresetEntity;
import ua.talos.assets.internal.persistence.MaterialPresetRepository;
import ua.talos.assets.internal.persistence.ModelAssetEntity;
import ua.talos.assets.internal.persistence.ModelAssetRepository;
import ua.talos.assets.internal.persistence.TexturePackEntity;
import ua.talos.assets.internal.persistence.TexturePackRepository;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Idempotently seeds starter 3D .glb models, 5 camouflage/surface texture packs (256x256 PNG albedo + thermal),
 * and default material presets into PostgreSQL and local storage on first launch.
 */
@Component
@Order(20)
public class AssetsStarterSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AssetsStarterSeeder.class);

    public static final UUID STARTER_TANK_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    public static final UUID STARTER_UAV_ID = UUID.fromString("20000000-0000-4000-8000-000000000002");

    public static final UUID TEX_MM14_ID = UUID.fromString("21000000-0000-4000-8000-000000000001");
    public static final UUID TEX_OLIVE_ID = UUID.fromString("21000000-0000-4000-8000-000000000002");
    public static final UUID TEX_WINTER_ID = UUID.fromString("21000000-0000-4000-8000-000000000003");
    public static final UUID TEX_CIVILIAN_ID = UUID.fromString("21000000-0000-4000-8000-000000000004");
    public static final UUID TEX_HOSTILE_ID = UUID.fromString("21000000-0000-4000-8000-000000000005");

    private final ModelAssetRepository modelRepo;
    private final TexturePackRepository textureRepo;
    private final MaterialPresetRepository presetRepo;
    private final AssetStorageService storageService;
    private final GltfMetadataParser gltfParser;
    private final ObjectMapper objectMapper;

    public AssetsStarterSeeder(
            ModelAssetRepository modelRepo,
            TexturePackRepository textureRepo,
            MaterialPresetRepository presetRepo,
            AssetStorageService storageService,
            GltfMetadataParser gltfParser,
            ObjectMapper objectMapper
    ) {
        this.modelRepo = modelRepo;
        this.textureRepo = textureRepo;
        this.presetRepo = presetRepo;
        this.storageService = storageService;
        this.gltfParser = gltfParser;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (modelRepo.count() > 0 || textureRepo.count() > 0) {
            return;
        }

        Instant now = Instant.now();

        // 1. Seed 5 starter texture packs (256x256 PNG albedo + 256x256 PNG FLIR thermal masks)
        TexturePackEntity mm14 = seedTexturePack(
                TEX_MM14_ID,
                "Піксель ЗСУ (ММ-14)",
                "Штатний чотириколірний цифровий камуфляж Збройних Сил України",
                TextureCategory.CAMO,
                "#5d664f", 0.82, 0.10, 0.35,
                ProceduralTextureGenerator.generateMm14PixelCamoPng(),
                ProceduralTextureGenerator.generateThermalMaskPng(0.28, 0.82, 1101L),
                now
        );
        TexturePackEntity olive = seedTexturePack(
                TEX_OLIVE_ID,
                "Олива польова",
                "Матова польова оливкова фарба для бронетехніки та фортифікації",
                TextureCategory.CAMO,
                "#4b563c", 0.80, 0.15, 0.38,
                ProceduralTextureGenerator.generateOliveFieldPng(),
                ProceduralTextureGenerator.generateThermalMaskPng(0.30, 0.85, 1102L),
                now
        );
        TexturePackEntity winter = seedTexturePack(
                TEX_WINTER_ID,
                "Зимовий камуфляж",
                "Зимове біло-сіре маскувальне покриття для снігового фону",
                TextureCategory.CAMO,
                "#cfd3d6", 0.86, 0.08, 0.24,
                ProceduralTextureGenerator.generateWinterCamoPng(),
                ProceduralTextureGenerator.generateThermalMaskPng(0.20, 0.72, 1103L),
                now
        );
        TexturePackEntity civilian = seedTexturePack(
                TEX_CIVILIAN_ID,
                "Цивільний білий",
                "Нейтральне матове світле покриття (цивільний транспорт / БПЛА)",
                TextureCategory.SURFACE,
                "#d8dce0", 0.55, 0.18, 0.30,
                ProceduralTextureGenerator.generateCivilianWhitePng(),
                ProceduralTextureGenerator.generateThermalMaskPng(0.25, 0.68, 1104L),
                now
        );
        TexturePackEntity hostile = seedTexturePack(
                TEX_HOSTILE_ID,
                "Противник (Темно-зелений)",
                "Темно-зелений болотний камуфляж техніки противника",
                TextureCategory.CAMO,
                "#384539", 0.78, 0.18, 0.42,
                ProceduralTextureGenerator.generateHostileDarkGreenPng(),
                ProceduralTextureGenerator.generateThermalMaskPng(0.34, 0.88, 1105L),
                now
        );

        // 2. Seed starter Main Battle Tank (.glb)
        byte[] tankGlb = GlbBuilder.buildStarterTank(objectMapper);
        ModelAssetEntity tank = seedModel(
                STARTER_TANK_ID,
                "Танк / ОБТ (Стартова модель)",
                AssetCategory.VEHICLE,
                DamageState.INTACT,
                "starter_mbt_tank.glb",
                tankGlb,
                ProceduralTextureGenerator.generateStarterThumbnailPng(true),
                new NodeMapping("turret", "barrel", List.of(), "muzzlePoint", "opticsPoint"),
                new HitboxSpec(3.6, 6.9, 2.3, 1.15),
                List.of("танк", "ОБТ", "бронетехніка", "starter"),
                now
        );

        // 3. Seed starter Quadcopter UAV (.glb)
        byte[] uavGlb = GlbBuilder.buildStarterQuadcopter(objectMapper);
        ModelAssetEntity uav = seedModel(
                STARTER_UAV_ID,
                "БПЛА Квадрокоптер (Стартова модель)",
                AssetCategory.UAV,
                DamageState.INTACT,
                "starter_quadcopter_uav.glb",
                uavGlb,
                ProceduralTextureGenerator.generateStarterThumbnailPng(false),
                new NodeMapping(null, null, List.of("rotor_fl", "rotor_fr", "rotor_rl", "rotor_rr"), null, "opticsPoint"),
                new HitboxSpec(0.65, 0.65, 0.25, 0.125),
                List.of("БПЛА", "квадрокоптер", "дрон", "FPV", "starter"),
                now
        );

        // 4. Seed default Material Presets linking texture packs to starter models
        seedTankPreset(tank.getId(), "Піксель ЗСУ (ММ-14)", mm14, true, now);
        seedTankPreset(tank.getId(), "Олива польова", olive, false, now);
        seedTankPreset(tank.getId(), "Зимовий камуфляж", winter, false, now);
        seedTankPreset(tank.getId(), "Противник (Темно-зелений)", hostile, false, now);

        seedUavPreset(uav.getId(), "Цивільний білий", civilian, true, now);
        seedUavPreset(uav.getId(), "Піксель ЗСУ (ММ-14)", mm14, false, now);
        seedUavPreset(uav.getId(), "Противник (Темно-зелений)", hostile, false, now);

        log.info("TALOS starter 3D assets seeded: 2 .glb models, 5 texture packs (albedo + FLIR thermal), 7 material presets");
    }

    private TexturePackEntity seedTexturePack(
            UUID id,
            String name,
            String description,
            TextureCategory category,
            String baseColorHex,
            double roughness,
            double metalness,
            double thermalHeat,
            byte[] albedoPng,
            byte[] thermalPng,
            Instant now
    ) {
        TexturePackEntity entity = new TexturePackEntity(
                id, name, description, category, baseColorHex, roughness, metalness, thermalHeat, "system", now
        );
        entity.setAlbedoPath(storageService.saveTextureMap(id, TextureMapSlot.ALBEDO, albedoPng, null));
        entity.setThermalPath(storageService.saveTextureMap(id, TextureMapSlot.THERMAL, thermalPng, null));
        return textureRepo.save(entity);
    }

    private ModelAssetEntity seedModel(
            UUID id,
            String name,
            AssetCategory category,
            DamageState damageState,
            String filename,
            byte[] glbBytes,
            byte[] thumbnailPng,
            NodeMapping nodeMapping,
            HitboxSpec hitbox,
            List<String> tags,
            Instant now
    ) {
        GltfMetadataParser.ParsedGltf parsed = gltfParser.parseAndValidate(glbBytes, filename);
        String sha256 = storageService.sha256Hex(glbBytes);
        String glbPath = storageService.saveModelFile(id, filename, parsed.format(), glbBytes);
        String thumbPath = storageService.saveThumbnail(id, thumbnailPng, null);

        return modelRepo.save(new ModelAssetEntity(
                id,
                name,
                category,
                damageState,
                glbPath,
                filename,
                glbBytes.length,
                sha256,
                parsed.polygonCount(),
                parsed.meshCount(),
                parsed.materialSlots(),
                parsed.nodeNames(),
                thumbPath,
                1.0,
                0.0,
                0.0,
                nodeMapping,
                hitbox,
                tags,
                "system",
                now
        ));
    }

    private void seedTankPreset(UUID modelId, String presetName, TexturePackEntity primaryPack, boolean isDefault, Instant now) {
        Map<String, SlotMaterialOverride> overrides = new LinkedHashMap<>();
        overrides.put("armor_primary", new SlotMaterialOverride(
                primaryPack.getId(),
                primaryPack.getBaseColorHex(),
                primaryPack.getRoughnessFactor(),
                primaryPack.getMetalnessFactor(),
                primaryPack.getThermalHeatLevel()
        ));
        overrides.put("tracks_dark", new SlotMaterialOverride(null, "#252729", 0.88, 0.35, 0.45));
        overrides.put("engine_bay", new SlotMaterialOverride(null, "#393e38", 0.70, 0.42, 0.88));
        presetRepo.save(new MaterialPresetEntity(UUID.randomUUID(), modelId, presetName, overrides, isDefault, now));
    }

    private void seedUavPreset(UUID modelId, String presetName, TexturePackEntity primaryPack, boolean isDefault, Instant now) {
        Map<String, SlotMaterialOverride> overrides = new LinkedHashMap<>();
        overrides.put("armor_primary", new SlotMaterialOverride(
                primaryPack.getId(),
                primaryPack.getBaseColorHex(),
                primaryPack.getRoughnessFactor(),
                primaryPack.getMetalnessFactor(),
                primaryPack.getThermalHeatLevel()
        ));
        overrides.put("tracks_dark", new SlotMaterialOverride(null, "#1e2024", 0.62, 0.24, 0.28));
        overrides.put("engine_bay", new SlotMaterialOverride(null, "#353940", 0.52, 0.45, 0.68));
        presetRepo.save(new MaterialPresetEntity(UUID.randomUUID(), modelId, presetName, overrides, isDefault, now));
    }
}
