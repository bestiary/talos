package ua.talos.catalog.internal.service;

import org.springframework.context.ApplicationEventPublisher;
import ua.talos.assets.api.AssetCategory;
import ua.talos.assets.api.AssetsQueryService;
import ua.talos.assets.api.DamageState;
import ua.talos.assets.api.HitboxSpec;
import ua.talos.assets.api.MaterialPresetDto;
import ua.talos.assets.api.ModelAssetDto;
import ua.talos.assets.api.NodeMapping;
import ua.talos.assets.api.SlotMaterialOverride;
import ua.talos.assets.api.TextureCategory;
import ua.talos.assets.api.TextureMapSlot;
import ua.talos.assets.api.TexturePackDto;
import ua.talos.catalog.internal.persistence.AmmoDefEntity;
import ua.talos.catalog.internal.persistence.AmmoDefRepository;
import ua.talos.catalog.internal.persistence.CommsDefEntity;
import ua.talos.catalog.internal.persistence.CommsDefRepository;
import ua.talos.catalog.internal.persistence.EwDefEntity;
import ua.talos.catalog.internal.persistence.EwDefRepository;
import ua.talos.catalog.internal.persistence.MapObjectTemplateEntity;
import ua.talos.catalog.internal.persistence.MapObjectTemplateRepository;
import ua.talos.catalog.internal.persistence.SensorDefEntity;
import ua.talos.catalog.internal.persistence.SensorDefRepository;
import ua.talos.catalog.internal.persistence.UnitTemplateEntity;
import ua.talos.catalog.internal.persistence.UnitTemplateRepository;
import ua.talos.catalog.internal.persistence.WeaponDefEntity;
import ua.talos.catalog.internal.persistence.WeaponDefRepository;
import ua.talos.shared.api.AuditLogRequestedEvent;
import ua.talos.shared.api.AuthenticatedUser;
import ua.talos.shared.api.CurrentUserProvider;
import ua.talos.symbology.api.SavedSymbolDto;
import ua.talos.symbology.api.Sidc20;
import ua.talos.symbology.api.SymbologyQueryService;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Pure Java in-memory test harness for CatalogService and CatalogPackService (no ByteBuddy agent required).
 */
final class InMemoryCatalogTestHarness {

    final AmmoDefRepository ammoRepo;
    final WeaponDefRepository weaponRepo;
    final SensorDefRepository sensorRepo;
    final CommsDefRepository commsRepo;
    final EwDefRepository ewRepo;
    final UnitTemplateRepository unitRepo;
    final MapObjectTemplateRepository mapObjectRepo;
    final FakeAssetsQueryService assetsQueryService = new FakeAssetsQueryService();
    final List<AuditLogRequestedEvent> auditEvents = new ArrayList<>();
    final CatalogService catalogService;

    InMemoryCatalogTestHarness() {
        this.ammoRepo = createRepo(AmmoDefRepository.class, AmmoDefEntity::getId, AmmoDefEntity::getCode);
        this.weaponRepo = createRepo(WeaponDefRepository.class, WeaponDefEntity::getId, WeaponDefEntity::getCode);
        this.sensorRepo = createRepo(SensorDefRepository.class, SensorDefEntity::getId, SensorDefEntity::getCode);
        this.commsRepo = createRepo(CommsDefRepository.class, CommsDefEntity::getId, CommsDefEntity::getCode);
        this.ewRepo = createRepo(EwDefRepository.class, EwDefEntity::getId, EwDefEntity::getCode);
        this.unitRepo = createRepo(UnitTemplateRepository.class, UnitTemplateEntity::getId, UnitTemplateEntity::getCode);
        this.mapObjectRepo = createRepo(MapObjectTemplateRepository.class, MapObjectTemplateEntity::getId, MapObjectTemplateEntity::getCode);

        SymbologyQueryService symbology = new SymbologyQueryService() {
            @Override
            public Sidc20 validateSidc(String sidc20) {
                return Sidc20.parse(sidc20);
            }

            @Override
            public Optional<SavedSymbolDto> findSavedSymbolById(UUID id) {
                return Optional.empty();
            }
        };

        CurrentUserProvider userProvider = () -> Optional.of(
                new AuthenticatedUser(UUID.randomUUID(), "admin", "ADMIN", "WS-01")
        );

        ApplicationEventPublisher publisher = event -> {
            if (event instanceof AuditLogRequestedEvent audit) {
                auditEvents.add(audit);
            }
        };

        this.catalogService = new CatalogService(
                ammoRepo, weaponRepo, sensorRepo, commsRepo, ewRepo, unitRepo, mapObjectRepo,
                symbology, assetsQueryService, userProvider, publisher
        );
    }

    @SuppressWarnings("unchecked")
    private static <R, E> R createRepo(Class<R> iface, Function<E, UUID> idFn, Function<E, String> codeFn) {
        Map<UUID, E> store = new LinkedHashMap<>();
        return (R) Proxy.newProxyInstance(
                iface.getClassLoader(),
                new Class<?>[]{iface},
                (proxy, method, args) -> switch (method.getName()) {
                    case "save" -> {
                        E entity = (E) args[0];
                        store.put(idFn.apply(entity), entity);
                        yield entity;
                    }
                    case "findById" -> Optional.ofNullable(store.get((UUID) args[0]));
                    case "existsById" -> store.containsKey((UUID) args[0]);
                    case "findByCode" -> {
                        String code = (String) args[0];
                        yield store.values().stream().filter(e -> code.equals(codeFn.apply(e))).findFirst();
                    }
                    case "existsByCode" -> {
                        String code = (String) args[0];
                        yield store.values().stream().anyMatch(e -> code.equals(codeFn.apply(e)));
                    }
                    case "findAllByOrderByCodeAsc" -> store.values().stream()
                            .sorted(Comparator.comparing(codeFn))
                            .toList();
                    case "count" -> (long) store.size();
                    case "delete" -> {
                        E entity = (E) args[0];
                        store.remove(idFn.apply(entity));
                        yield null;
                    }
                    case "deleteById" -> {
                        store.remove((UUID) args[0]);
                        yield null;
                    }
                    case "toString" -> iface.getSimpleName() + "(inMemory)";
                    default -> throw new UnsupportedOperationException("Unsupported repo method: " + method.getName());
                }
        );
    }

    static final class FakeAssetsQueryService implements AssetsQueryService {
        final Map<UUID, ModelAssetDto> models = new LinkedHashMap<>();
        final Map<UUID, byte[]> modelBytes = new LinkedHashMap<>();
        final Map<UUID, TexturePackDto> textures = new LinkedHashMap<>();
        final Map<UUID, Map<TextureMapSlot, byte[]>> textureBytes = new LinkedHashMap<>();
        final Map<UUID, MaterialPresetDto> presets = new LinkedHashMap<>();

        void putModel(ModelAssetDto dto, byte[] bytes) {
            models.put(dto.id(), dto);
            if (bytes != null) modelBytes.put(dto.id(), bytes);
        }

        void putTexture(TexturePackDto dto, Map<TextureMapSlot, byte[]> maps) {
            textures.put(dto.id(), dto);
            if (maps != null) textureBytes.put(dto.id(), new EnumMap<>(maps));
        }

        void putPreset(MaterialPresetDto dto) {
            presets.put(dto.id(), dto);
        }

        @Override
        public Optional<ModelAssetDto> findModelById(UUID id) {
            return Optional.ofNullable(models.get(id));
        }

        @Override
        public Optional<TexturePackDto> findTexturePackById(UUID id) {
            return Optional.ofNullable(textures.get(id));
        }

        @Override
        public Optional<MaterialPresetDto> findMaterialPresetById(UUID id) {
            return Optional.ofNullable(presets.get(id));
        }

        @Override
        public List<MaterialPresetDto> listPresetsForModel(UUID modelId) {
            return presets.values().stream().filter(p -> modelId.equals(p.modelId())).toList();
        }

        @Override
        public List<ModelAssetDto> listAllModels() {
            return List.copyOf(models.values());
        }

        @Override
        public List<TexturePackDto> listAllTexturePacks() {
            return List.copyOf(textures.values());
        }

        @Override
        public Optional<byte[]> readModelBytes(UUID modelId) {
            return Optional.ofNullable(modelBytes.get(modelId));
        }

        @Override
        public Optional<byte[]> readTextureMapBytes(UUID texturePackId, TextureMapSlot slot) {
            Map<TextureMapSlot, byte[]> map = textureBytes.get(texturePackId);
            return map == null ? Optional.empty() : Optional.ofNullable(map.get(slot));
        }

        @Override
        public ModelAssetDto upsertModelFromPack(
                UUID id, String name, AssetCategory category, DamageState damageState,
                String originalFilename, byte[] glbBytes, double scale, double rotationOffsetDeg,
                double pivotY, NodeMapping nodeMapping, HitboxSpec hitbox, List<String> tags
        ) {
            UUID targetId = id != null ? id : UUID.randomUUID();
            Instant now = Instant.now();
            ModelAssetDto dto = new ModelAssetDto(
                    targetId, name, category, damageState, originalFilename,
                    glbBytes == null ? 0 : glbBytes.length, "sha",
                    "/api/v1/assets/models/" + targetId + "/file", null,
                    100, 1, List.of("hull"), List.of("root"),
                    scale, rotationOffsetDeg, pivotY,
                    nodeMapping == null ? NodeMapping.empty() : nodeMapping,
                    hitbox == null ? HitboxSpec.defaultSpec() : hitbox,
                    null, null, null, tags == null ? List.of() : tags, "admin", now, now
            );
            models.put(targetId, dto);
            if (glbBytes != null) {
                modelBytes.put(targetId, glbBytes);
            }
            return dto;
        }

        @Override
        public TexturePackDto upsertTexturePackFromPack(
                UUID id, String name, String description, TextureCategory category,
                String baseColorHex, double roughnessFactor, double metalnessFactor,
                double thermalHeatLevel, Map<TextureMapSlot, byte[]> mapBytes
        ) {
            UUID targetId = id != null ? id : UUID.randomUUID();
            Instant now = Instant.now();
            TexturePackDto dto = new TexturePackDto(
                    targetId, name, description, category,
                    null, null, null, null,
                    baseColorHex, roughnessFactor, metalnessFactor, thermalHeatLevel,
                    "admin", now, now
            );
            textures.put(targetId, dto);
            if (mapBytes != null) {
                textureBytes.computeIfAbsent(targetId, k -> new EnumMap<>(TextureMapSlot.class)).putAll(mapBytes);
            }
            return dto;
        }

        @Override
        public MaterialPresetDto upsertPresetFromPack(
                UUID id, UUID modelId, String name, Map<String, SlotMaterialOverride> slotOverrides, boolean defaultPreset
        ) {
            UUID targetId = id != null ? id : UUID.randomUUID();
            Instant now = Instant.now();
            MaterialPresetDto dto = new MaterialPresetDto(
                    targetId, modelId, name, slotOverrides == null ? Map.of() : slotOverrides, defaultPreset, now, now
            );
            presets.put(targetId, dto);
            return dto;
        }
    }
}
