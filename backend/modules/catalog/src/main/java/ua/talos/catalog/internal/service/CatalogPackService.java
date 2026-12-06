package ua.talos.catalog.internal.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.assets.api.AssetsQueryService;
import ua.talos.assets.api.MaterialPresetDto;
import ua.talos.assets.api.ModelAssetDto;
import ua.talos.assets.api.SlotMaterialOverride;
import ua.talos.assets.api.TextureMapSlot;
import ua.talos.assets.api.TexturePackDto;
import ua.talos.catalog.api.AmmoDefDto;
import ua.talos.catalog.api.CatalogJsonImportPayload;
import ua.talos.catalog.api.CommsDefDto;
import ua.talos.catalog.api.EwDefDto;
import ua.talos.catalog.api.MapObjectTemplateDto;
import ua.talos.catalog.api.PackImportReportDto;
import ua.talos.catalog.api.SensorDefDto;
import ua.talos.catalog.api.UnitTemplateDto;
import ua.talos.catalog.api.WeaponDefDto;
import ua.talos.catalog.internal.persistence.AmmoDefEntity;
import ua.talos.catalog.internal.persistence.CommsDefEntity;
import ua.talos.catalog.internal.persistence.EwDefEntity;
import ua.talos.catalog.internal.persistence.SensorDefEntity;
import ua.talos.catalog.internal.persistence.WeaponDefEntity;
import ua.talos.shared.api.AuditLogRequestedEvent;
import ua.talos.shared.api.ValidationException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Exports and imports portable .talos-pack.zip bundles (manifest.json + embedded .glb models + texture maps)
 * as well as direct JSON TTX catalog payloads.
 */
@Service
public class CatalogPackService {

    public static final String FORMAT_VERSION = "1.0";

    private static final long MAX_ZIP_BYTES = 100L * 1024L * 1024L;
    private static final long MAX_TOTAL_UNCOMPRESSED_BYTES = 256L * 1024L * 1024L;
    private static final long MAX_SINGLE_ENTRY_BYTES = 100L * 1024L * 1024L;
    private static final int MAX_ZIP_ENTRIES = 2000;

    private final CatalogService catalogService;
    private final AssetsQueryService assetsQueryService;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    public CatalogPackService(
            CatalogService catalogService,
            AssetsQueryService assetsQueryService,
            ObjectMapper objectMapper,
            ApplicationEventPublisher eventPublisher
    ) {
        this.catalogService = catalogService;
        this.assetsQueryService = assetsQueryService;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public byte[] exportPack(boolean includeAssets, String rawPackName) {
        String packName = sanitizePackName(rawPackName);

        List<AmmoDefDto> ammo = catalogService.listAmmo(null, null);
        List<WeaponDefDto> weapons = catalogService.listWeapons(null, null);
        List<SensorDefDto> sensors = catalogService.listSensors(null, null);
        List<CommsDefDto> comms = catalogService.listComms(null);
        List<EwDefDto> ew = catalogService.listEw(null, null);
        List<UnitTemplateDto> units = catalogService.listUnits(null, null);
        List<MapObjectTemplateDto> mapObjects = catalogService.listMapObjects(null, null);

        List<ModelAssetDto> exportedModels = new ArrayList<>();
        List<TexturePackDto> exportedTexturePacks = new ArrayList<>();
        List<MaterialPresetDto> exportedPresets = new ArrayList<>();
        Map<String, byte[]> binaryEntries = new LinkedHashMap<>();

        if (includeAssets) {
            Set<UUID> modelIds = new LinkedHashSet<>();
            Set<UUID> explicitPresetIds = new LinkedHashSet<>();
            for (UnitTemplateDto u : units) {
                if (u.defaultAssetId() != null) modelIds.add(u.defaultAssetId());
                if (u.defaultMaterialId() != null) explicitPresetIds.add(u.defaultMaterialId());
            }
            for (MapObjectTemplateDto m : mapObjects) {
                if (m.defaultAssetId() != null) modelIds.add(m.defaultAssetId());
                if (m.defaultMaterialId() != null) explicitPresetIds.add(m.defaultMaterialId());
            }

            // Expand damage-state model references
            List<UUID> initialModelIds = List.copyOf(modelIds);
            for (UUID modelId : initialModelIds) {
                assetsQueryService.findModelById(modelId).ifPresent(model -> {
                    if (model.intactAssetId() != null) modelIds.add(model.intactAssetId());
                    if (model.damagedAssetId() != null) modelIds.add(model.damagedAssetId());
                    if (model.destroyedAssetId() != null) modelIds.add(model.destroyedAssetId());
                });
            }

            Set<UUID> collectedPresetIds = new LinkedHashSet<>();
            Set<UUID> texturePackIds = new LinkedHashSet<>();

            for (UUID modelId : modelIds) {
                assetsQueryService.findModelById(modelId).ifPresent(model -> {
                    exportedModels.add(model);
                    assetsQueryService.readModelBytes(modelId).ifPresent(bytes -> {
                        String safeName = sanitizeZipFilename(model.originalFilename(), "model.glb");
                        binaryEntries.put("assets/models/" + modelId + "/" + safeName, bytes);
                    });
                    for (MaterialPresetDto preset : assetsQueryService.listPresetsForModel(modelId)) {
                        if (collectedPresetIds.add(preset.id())) {
                            exportedPresets.add(preset);
                            collectTextureIdsFromPreset(preset, texturePackIds);
                        }
                    }
                });
            }

            for (UUID presetId : explicitPresetIds) {
                if (!collectedPresetIds.contains(presetId)) {
                    assetsQueryService.findMaterialPresetById(presetId).ifPresent(preset -> {
                        if (collectedPresetIds.add(preset.id())) {
                            exportedPresets.add(preset);
                            collectTextureIdsFromPreset(preset, texturePackIds);
                        }
                    });
                }
            }

            for (UUID texId : texturePackIds) {
                assetsQueryService.findTexturePackById(texId).ifPresent(tex -> {
                    exportedTexturePacks.add(tex);
                    for (TextureMapSlot slot : TextureMapSlot.values()) {
                        assetsQueryService.readTextureMapBytes(texId, slot).ifPresent(bytes ->
                                binaryEntries.put("assets/textures/" + texId + "/" + slot.key() + ".png", bytes)
                        );
                    }
                });
            }
        }

        TalosPackManifest manifest = new TalosPackManifest(
                FORMAT_VERSION,
                packName,
                Instant.now(),
                includeAssets,
                ammo,
                weapons,
                sensors,
                comms,
                ew,
                units,
                mapObjects,
                exportedModels,
                exportedTexturePacks,
                exportedPresets
        );

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            byte[] manifestJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(manifest);
            writeZipEntry(zos, "manifest.json", manifestJson);
            for (Map.Entry<String, byte[]> entry : binaryEntries.entrySet()) {
                writeZipEntry(zos, entry.getKey(), entry.getValue());
            }
            zos.finish();
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to build .talos-pack.zip archive", ex);
        }
    }

    @Transactional
    public PackImportReportDto importPack(byte[] zipBytes, String ipAddress) {
        if (zipBytes == null || zipBytes.length == 0) {
            throw new ValidationException("EMPTY_PACK", "Uploaded .talos-pack.zip file is empty");
        }
        if (zipBytes.length > MAX_ZIP_BYTES) {
            throw new ValidationException("PACK_TOO_LARGE", "Uploaded .talos-pack.zip exceeds 100 MB limit");
        }

        byte[] manifestBytes = null;
        Map<UUID, NamedBinary> modelBinaries = new HashMap<>();
        Map<UUID, Map<TextureMapSlot, byte[]>> textureBinaries = new HashMap<>();
        List<String> warnings = new ArrayList<>();

        int entryCount = 0;
        long totalUncompressed = 0L;

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new ValidationException("PACK_TOO_MANY_ENTRIES", "Pack archive exceeds maximum entry count");
                }
                String safePath = validateAndNormalizeZipEntryName(entry.getName());
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }

                long remaining = MAX_TOTAL_UNCOMPRESSED_BYTES - totalUncompressed;
                byte[] content = readBounded(zis, Math.min(MAX_SINGLE_ENTRY_BYTES, remaining));
                totalUncompressed += content.length;
                zis.closeEntry();

                if ("manifest.json".equals(safePath)) {
                    manifestBytes = content;
                } else if (safePath.startsWith("assets/models/")) {
                    parseModelBinaryEntry(safePath, content, modelBinaries, warnings);
                } else if (safePath.startsWith("assets/textures/")) {
                    parseTextureBinaryEntry(safePath, content, textureBinaries, warnings);
                }
            }
        } catch (ValidationException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ValidationException("INVALID_ZIP_ARCHIVE", "Failed to read .talos-pack.zip archive: " + ex.getMessage());
        }

        if (manifestBytes == null) {
            throw new ValidationException("MISSING_MANIFEST", "Pack archive does not contain manifest.json");
        }

        TalosPackManifest manifest;
        try {
            manifest = objectMapper.readValue(manifestBytes, TalosPackManifest.class);
        } catch (IOException ex) {
            throw new ValidationException("INVALID_MANIFEST_JSON", "Failed to parse manifest.json: " + ex.getMessage());
        }

        if (manifest.formatVersion() == null || !FORMAT_VERSION.equals(manifest.formatVersion().trim())) {
            throw new ValidationException("UNSUPPORTED_PACK_VERSION",
                    "Unsupported pack formatVersion: " + manifest.formatVersion());
        }

        int texturePacksImported = 0;
        int modelsImported = 0;
        int presetsImported = 0;

        // 1. Import texture packs first (presets reference texture packs)
        for (TexturePackDto tex : manifest.texturePacks()) {
            if (tex == null) continue;
            Map<TextureMapSlot, byte[]> maps = tex.id() != null ? textureBinaries.get(tex.id()) : null;
            assetsQueryService.upsertTexturePackFromPack(
                    tex.id(),
                    tex.name(),
                    tex.description(),
                    tex.category(),
                    tex.baseColorHex(),
                    tex.roughnessFactor(),
                    tex.metalnessFactor(),
                    tex.thermalHeatLevel(),
                    maps
            );
            texturePacksImported++;
        }

        // 2. Import 3D models
        for (ModelAssetDto model : manifest.models()) {
            if (model == null) continue;
            NamedBinary bin = model.id() != null ? modelBinaries.get(model.id()) : null;
            boolean alreadyExists = model.id() != null && assetsQueryService.findModelById(model.id()).isPresent();
            if (bin == null && !alreadyExists) {
                warnings.add("Model '" + model.name() + "' (" + model.id() + ") skipped: binary .glb not present in pack");
                continue;
            }
            String filename = bin != null ? bin.filename() : model.originalFilename();
            byte[] glbBytes = bin != null ? bin.bytes() : null;
            assetsQueryService.upsertModelFromPack(
                    model.id(),
                    model.name(),
                    model.category(),
                    model.damageState(),
                    filename,
                    glbBytes,
                    model.scale() > 0 ? model.scale() : 1.0,
                    model.rotationOffsetDeg(),
                    model.pivotY(),
                    model.nodeMapping(),
                    model.hitbox(),
                    model.tags()
            );
            modelsImported++;
        }

        // 3. Import material presets
        for (MaterialPresetDto preset : manifest.materialPresets()) {
            if (preset == null) continue;
            if (preset.modelId() == null || assetsQueryService.findModelById(preset.modelId()).isEmpty()) {
                warnings.add("Material preset '" + preset.name() + "' skipped: parent model " + preset.modelId() + " unavailable");
                continue;
            }
            assetsQueryService.upsertPresetFromPack(
                    preset.id(),
                    preset.modelId(),
                    preset.name(),
                    preset.slotOverrides(),
                    preset.isDefault()
            );
            presetsImported++;
        }

        // 4. Upsert all 7 catalog collections by code (preserving UUIDs when new, remapping references if merged)
        UpsertCounts counts = upsertCatalogCollections(
                manifest.ammo(),
                manifest.weapons(),
                manifest.sensors(),
                manifest.comms(),
                manifest.ew(),
                manifest.unitTemplates(),
                manifest.mapObjectTemplates(),
                warnings
        );

        String packName = sanitizePackName(manifest.packName());
        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "CATALOG_PACK_IMPORTED",
                "CATALOG_PACK",
                packName,
                Map.of(
                        "modelsImported", modelsImported,
                        "texturePacksImported", texturePacksImported,
                        "materialPresetsImported", presetsImported,
                        "unitTemplatesUpserted", counts.units(),
                        "mapObjectTemplatesUpserted", counts.mapObjects()
                ),
                ipAddress
        ));

        return new PackImportReportDto(
                packName,
                FORMAT_VERSION,
                modelsImported,
                texturePacksImported,
                presetsImported,
                counts.ammo(),
                counts.weapons(),
                counts.sensors(),
                counts.comms(),
                counts.ew(),
                counts.units(),
                counts.mapObjects(),
                warnings
        );
    }

    @Transactional
    public PackImportReportDto importJson(CatalogJsonImportPayload payload, String ipAddress) {
        if (payload == null) {
            throw new ValidationException("EMPTY_IMPORT_PAYLOAD", "JSON import payload must not be null");
        }
        List<String> warnings = new ArrayList<>();
        UpsertCounts counts = upsertCatalogCollections(
                payload.ammo(),
                payload.weapons(),
                payload.sensors(),
                payload.comms(),
                payload.ew(),
                payload.unitTemplates(),
                payload.mapObjectTemplates(),
                warnings
        );

        String packName = sanitizePackName(payload.packName() == null || payload.packName().isBlank()
                ? "json-ttx-import" : payload.packName());
        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "CATALOG_JSON_IMPORTED",
                "CATALOG_JSON",
                packName,
                Map.of(
                        "ammoUpserted", counts.ammo(),
                        "weaponsUpserted", counts.weapons(),
                        "sensorsUpserted", counts.sensors(),
                        "commsUpserted", counts.comms(),
                        "ewUpserted", counts.ew(),
                        "unitTemplatesUpserted", counts.units(),
                        "mapObjectTemplatesUpserted", counts.mapObjects()
                ),
                ipAddress
        ));

        return new PackImportReportDto(
                packName,
                FORMAT_VERSION,
                0,
                0,
                0,
                counts.ammo(),
                counts.weapons(),
                counts.sensors(),
                counts.comms(),
                counts.ew(),
                counts.units(),
                counts.mapObjects(),
                warnings
        );
    }

    // ==================== Internal Helpers ====================

    private UpsertCounts upsertCatalogCollections(
            List<AmmoDefDto> ammoList,
            List<WeaponDefDto> weaponList,
            List<SensorDefDto> sensorList,
            List<CommsDefDto> commsList,
            List<EwDefDto> ewList,
            List<UnitTemplateDto> unitList,
            List<MapObjectTemplateDto> mapObjectList,
            List<String> warnings
    ) {
        Map<UUID, UUID> ammoIdMap = new HashMap<>();
        int ammoCount = 0;
        for (AmmoDefDto dto : ammoList) {
            if (dto == null) continue;
            AmmoDefEntity saved = catalogService.upsertAmmoByCode(dto);
            if (dto.id() != null) ammoIdMap.put(dto.id(), saved.getId());
            ammoCount++;
        }

        Map<UUID, UUID> weaponIdMap = new HashMap<>();
        int weaponCount = 0;
        for (WeaponDefDto dto : weaponList) {
            if (dto == null) continue;
            WeaponDefEntity saved = catalogService.upsertWeaponByCode(dto, ammoIdMap);
            if (dto.id() != null) weaponIdMap.put(dto.id(), saved.getId());
            weaponCount++;
        }

        Map<UUID, UUID> sensorIdMap = new HashMap<>();
        int sensorCount = 0;
        for (SensorDefDto dto : sensorList) {
            if (dto == null) continue;
            SensorDefEntity saved = catalogService.upsertSensorByCode(dto);
            if (dto.id() != null) sensorIdMap.put(dto.id(), saved.getId());
            sensorCount++;
        }

        Map<UUID, UUID> commsIdMap = new HashMap<>();
        int commsCount = 0;
        for (CommsDefDto dto : commsList) {
            if (dto == null) continue;
            CommsDefEntity saved = catalogService.upsertCommsByCode(dto);
            if (dto.id() != null) commsIdMap.put(dto.id(), saved.getId());
            commsCount++;
        }

        Map<UUID, UUID> ewIdMap = new HashMap<>();
        int ewCount = 0;
        for (EwDefDto dto : ewList) {
            if (dto == null) continue;
            EwDefEntity saved = catalogService.upsertEwByCode(dto);
            if (dto.id() != null) ewIdMap.put(dto.id(), saved.getId());
            ewCount++;
        }

        int unitCount = 0;
        for (UnitTemplateDto dto : unitList) {
            if (dto == null) continue;
            catalogService.upsertUnitByCode(dto, weaponIdMap, ammoIdMap, sensorIdMap, commsIdMap, ewIdMap, warnings);
            unitCount++;
        }

        int mapObjCount = 0;
        for (MapObjectTemplateDto dto : mapObjectList) {
            if (dto == null) continue;
            catalogService.upsertMapObjectByCode(dto, warnings);
            mapObjCount++;
        }

        return new UpsertCounts(ammoCount, weaponCount, sensorCount, commsCount, ewCount, unitCount, mapObjCount);
    }

    static String validateAndNormalizeZipEntryName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new ValidationException("ZIP_SLIP_DETECTED", "ZIP entry name must not be blank");
        }
        if (rawName.indexOf('\0') >= 0 || rawName.contains("\\") || rawName.contains(":")) {
            throw new ValidationException("ZIP_SLIP_DETECTED", "Forbidden character in ZIP entry path: " + rawName);
        }
        if (rawName.startsWith("/")) {
            throw new ValidationException("ZIP_SLIP_DETECTED", "Absolute path not allowed in ZIP archive: " + rawName);
        }
        String[] segments = rawName.split("/");
        for (String seg : segments) {
            if ("..".equals(seg) || ".".equals(seg)) {
                throw new ValidationException("ZIP_SLIP_DETECTED", "Path traversal rejected in ZIP entry: " + rawName);
            }
        }
        Path virtualRoot = Path.of("talos-pack-root").toAbsolutePath().normalize();
        Path resolved = virtualRoot.resolve(rawName).normalize();
        if (!resolved.startsWith(virtualRoot)) {
            throw new ValidationException("ZIP_SLIP_DETECTED", "Path traversal rejected in ZIP entry: " + rawName);
        }
        return rawName;
    }

    private static void parseModelBinaryEntry(
            String path, byte[] content, Map<UUID, NamedBinary> target, List<String> warnings
    ) {
        // Expected: assets/models/<uuid>/<filename>
        String[] parts = path.split("/");
        if (parts.length != 4) {
            warnings.add("Ignored unexpected model entry path: " + path);
            return;
        }
        try {
            UUID modelId = UUID.fromString(parts[2]);
            target.put(modelId, new NamedBinary(parts[3], content));
        } catch (IllegalArgumentException ex) {
            warnings.add("Ignored model entry with invalid UUID: " + path);
        }
    }

    private static void parseTextureBinaryEntry(
            String path, byte[] content, Map<UUID, Map<TextureMapSlot, byte[]>> target, List<String> warnings
    ) {
        // Expected: assets/textures/<uuid>/<slot>.<ext>
        String[] parts = path.split("/");
        if (parts.length != 4) {
            warnings.add("Ignored unexpected texture entry path: " + path);
            return;
        }
        try {
            UUID texId = UUID.fromString(parts[2]);
            String filename = parts[3];
            int dot = filename.lastIndexOf('.');
            String slotRaw = dot > 0 ? filename.substring(0, dot) : filename;
            TextureMapSlot slot = TextureMapSlot.fromPathSegment(slotRaw);
            target.computeIfAbsent(texId, k -> new EnumMap<>(TextureMapSlot.class)).put(slot, content);
        } catch (Exception ex) {
            warnings.add("Ignored texture entry '" + path + "': " + ex.getMessage());
        }
    }

    private static byte[] readBounded(ZipInputStream zis, long maxBytes) throws IOException {
        if (maxBytes <= 0) {
            throw new ValidationException("PACK_UNCOMPRESSED_LIMIT", "Pack archive exceeds maximum uncompressed size limit");
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            long total = 0;
            int read;
            while ((read = zis.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new ValidationException("PACK_UNCOMPRESSED_LIMIT",
                            "Pack archive exceeds maximum uncompressed size limit");
                }
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static void writeZipEntry(ZipOutputStream zos, String name, byte[] bytes) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        zos.putNextEntry(entry);
        zos.write(bytes);
        zos.closeEntry();
    }

    private static void collectTextureIdsFromPreset(MaterialPresetDto preset, Set<UUID> target) {
        if (preset.slotOverrides() == null) return;
        for (SlotMaterialOverride ov : preset.slotOverrides().values()) {
            if (ov != null && ov.texturePackId() != null) {
                target.add(ov.texturePackId());
            }
        }
    }

    public static String sanitizePackName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "talos-catalog-pack";
        }
        String cleaned = raw.trim().replaceAll("[^a-zA-Z0-9._-]", "-").replaceAll("-+", "-");
        cleaned = cleaned.replaceAll("^[-.]+|[-.]+$", "");
        if (cleaned.isBlank()) {
            return "talos-catalog-pack";
        }
        return cleaned.length() > 80 ? cleaned.substring(0, 80) : cleaned;
    }

    private static String sanitizeZipFilename(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String cleaned = raw.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        if (cleaned.isBlank() || cleaned.contains("..")) return fallback;
        String lower = cleaned.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".glb") && !lower.endsWith(".gltf")) {
            return cleaned + ".glb";
        }
        return cleaned;
    }

    private record NamedBinary(String filename, byte[] bytes) {
    }

    private record UpsertCounts(int ammo, int weapons, int sensors, int comms, int ew, int units, int mapObjects) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TalosPackManifest(
            String formatVersion,
            String packName,
            Instant exportedAt,
            boolean includesAssets,
            List<AmmoDefDto> ammo,
            List<WeaponDefDto> weapons,
            List<SensorDefDto> sensors,
            List<CommsDefDto> comms,
            List<EwDefDto> ew,
            List<UnitTemplateDto> unitTemplates,
            List<MapObjectTemplateDto> mapObjectTemplates,
            List<ModelAssetDto> models,
            List<TexturePackDto> texturePacks,
            List<MaterialPresetDto> materialPresets
    ) {
        public TalosPackManifest {
            ammo = ammo == null ? List.of() : List.copyOf(ammo);
            weapons = weapons == null ? List.of() : List.copyOf(weapons);
            sensors = sensors == null ? List.of() : List.copyOf(sensors);
            comms = comms == null ? List.of() : List.copyOf(comms);
            ew = ew == null ? List.of() : List.copyOf(ew);
            unitTemplates = unitTemplates == null ? List.of() : List.copyOf(unitTemplates);
            mapObjectTemplates = mapObjectTemplates == null ? List.of() : List.copyOf(mapObjectTemplates);
            models = models == null ? List.of() : List.copyOf(models);
            texturePacks = texturePacks == null ? List.of() : List.copyOf(texturePacks);
            materialPresets = materialPresets == null ? List.of() : List.copyOf(materialPresets);
        }
    }
}
