package ua.talos.assets.internal.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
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
import ua.talos.assets.internal.persistence.MaterialPresetEntity;
import ua.talos.assets.internal.persistence.MaterialPresetRepository;
import ua.talos.assets.internal.persistence.ModelAssetEntity;
import ua.talos.assets.internal.persistence.ModelAssetRepository;
import ua.talos.assets.internal.persistence.TexturePackEntity;
import ua.talos.assets.internal.persistence.TexturePackRepository;
import ua.talos.shared.api.AuditLogRequestedEvent;
import ua.talos.shared.api.AuthenticatedUser;
import ua.talos.shared.api.CurrentUserProvider;
import ua.talos.shared.api.ResourceNotFoundException;
import ua.talos.shared.api.ValidationException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class AssetsService implements AssetsQueryService {

    private static final long MAX_MODEL_BYTES = 100L * 1024L * 1024L;
    private static final long MAX_TEXTURE_BYTES = 25L * 1024L * 1024L;
    private static final long MAX_THUMBNAIL_BYTES = 10L * 1024L * 1024L;
    private static final Pattern HEX_COLOR = Pattern.compile("^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})$");

    private final ModelAssetRepository modelRepo;
    private final TexturePackRepository textureRepo;
    private final MaterialPresetRepository presetRepo;
    private final GltfMetadataParser gltfParser;
    private final AssetStorageService storageService;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final HttpClient httpClient;

    public AssetsService(
            ModelAssetRepository modelRepo,
            TexturePackRepository textureRepo,
            MaterialPresetRepository presetRepo,
            GltfMetadataParser gltfParser,
            AssetStorageService storageService,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher
    ) {
        this.modelRepo = modelRepo;
        this.textureRepo = textureRepo;
        this.presetRepo = presetRepo;
        this.gltfParser = gltfParser;
        this.storageService = storageService;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    // ==================== AssetsQueryService (Public Module API) ====================

    @Override
    @Transactional(readOnly = true)
    public Optional<ModelAssetDto> findModelById(UUID id) {
        return modelRepo.findById(id).map(AssetsService::toModelDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TexturePackDto> findTexturePackById(UUID id) {
        return textureRepo.findById(id).map(AssetsService::toTextureDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MaterialPresetDto> findMaterialPresetById(UUID id) {
        return presetRepo.findById(id).map(AssetsService::toPresetDto);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MaterialPresetDto> listPresetsForModel(UUID modelId) {
        if (!modelRepo.existsById(modelId)) {
            throw new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + modelId);
        }
        return presetRepo.findByModelIdOrderByDefaultPresetDescNameAsc(modelId).stream()
                .map(AssetsService::toPresetDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModelAssetDto> listAllModels() {
        return modelRepo.findAllByOrderByUpdatedAtDesc().stream()
                .map(AssetsService::toModelDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TexturePackDto> listAllTexturePacks() {
        return textureRepo.findAllByOrderByUpdatedAtDesc().stream()
                .map(AssetsService::toTextureDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<byte[]> readModelBytes(UUID modelId) {
        if (modelId == null) {
            return Optional.empty();
        }
        return modelRepo.findById(modelId)
                .flatMap(m -> storageService.readBytesIfExists(m.getGlbPath()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<byte[]> readTextureMapBytes(UUID texturePackId, TextureMapSlot slot) {
        if (texturePackId == null || slot == null) {
            return Optional.empty();
        }
        return textureRepo.findById(texturePackId)
                .flatMap(t -> storageService.readBytesIfExists(t.getMapPath(slot)));
    }

    @Override
    @Transactional
    public ModelAssetDto upsertModelFromPack(
            UUID id,
            String name,
            AssetCategory category,
            DamageState damageState,
            String originalFilename,
            byte[] glbBytes,
            double scale,
            double rotationOffsetDeg,
            double pivotY,
            NodeMapping nodeMapping,
            HitboxSpec hitbox,
            List<String> tags
    ) {
        UUID targetId = id != null ? id : UUID.randomUUID();
        if (!Double.isFinite(scale) || scale <= 0.001 || scale > 1000.0) {
            throw new ValidationException("INVALID_SCALE", "Model scale must be between 0.001 and 1000.0");
        }
        if (!Double.isFinite(rotationOffsetDeg) || rotationOffsetDeg < -360.0 || rotationOffsetDeg > 360.0) {
            throw new ValidationException("INVALID_ROTATION", "Rotation offset must be between -360 and 360 degrees");
        }
        if (!Double.isFinite(pivotY) || pivotY < -1000.0 || pivotY > 1000.0) {
            throw new ValidationException("INVALID_PIVOT", "pivotY must be a finite value between -1000 and 1000");
        }
        NodeMapping cleanNodeMapping = nodeMapping == null ? NodeMapping.empty() : sanitizeNodeMapping(nodeMapping);
        List<String> cleanTags = sanitizeTags(tags);
        Instant now = Instant.now();

        Optional<ModelAssetEntity> existingOpt = modelRepo.findById(targetId);
        if (existingOpt.isPresent()) {
            ModelAssetEntity existing = existingOpt.get();
            if (name != null && !name.isBlank()) {
                existing.setName(capLength(name.trim(), 160));
            }
            if (category != null) {
                existing.setCategory(category);
            }
            if (damageState != null) {
                existing.setDamageState(damageState);
            }
            existing.setScale(scale);
            existing.setRotationOffsetDeg(rotationOffsetDeg);
            existing.setPivotY(pivotY);
            existing.setNodeMapping(cleanNodeMapping);
            if (hitbox != null) {
                validateHitbox(hitbox);
                existing.setHitbox(hitbox);
            }
            if (tags != null) {
                existing.setTags(cleanTags);
            }
            existing.setUpdatedAt(now);
            return toModelDto(modelRepo.save(existing));
        }

        if (glbBytes == null || glbBytes.length == 0) {
            throw new ValidationException("EMPTY_MODEL_FILE", "3D model binary is required for new model asset: " + targetId);
        }
        if (glbBytes.length > MAX_MODEL_BYTES) {
            throw new ValidationException("MODEL_TOO_LARGE", "3D model exceeds maximum allowed size of 100 MB");
        }

        String safeFilename = storageService.sanitizeOriginalFilename(originalFilename);
        GltfMetadataParser.ParsedGltf parsed = gltfParser.parseAndValidate(glbBytes, safeFilename);
        String sha256 = storageService.sha256Hex(glbBytes);
        String relativePath = storageService.saveModelFile(targetId, safeFilename, parsed.format(), glbBytes);

        HitboxSpec finalHitbox = hitbox != null ? hitbox : parsed.estimatedHitbox();
        validateHitbox(finalHitbox);

        String displayName = (name != null && !name.isBlank())
                ? capLength(name.trim(), 160)
                : capLength(stripExtension(safeFilename), 160);

        ModelAssetEntity created = new ModelAssetEntity(
                targetId,
                displayName,
                category == null ? AssetCategory.OTHER : category,
                damageState == null ? DamageState.INTACT : damageState,
                relativePath,
                safeFilename,
                glbBytes.length,
                sha256,
                parsed.polygonCount(),
                parsed.meshCount(),
                parsed.materialSlots(),
                parsed.nodeNames(),
                null,
                scale,
                rotationOffsetDeg,
                pivotY,
                cleanNodeMapping,
                finalHitbox,
                cleanTags,
                currentUsername(),
                now
        );
        return toModelDto(modelRepo.save(created));
    }

    @Override
    @Transactional
    public TexturePackDto upsertTexturePackFromPack(
            UUID id,
            String name,
            String description,
            TextureCategory category,
            String baseColorHex,
            double roughnessFactor,
            double metalnessFactor,
            double thermalHeatLevel,
            Map<TextureMapSlot, byte[]> mapBytes
    ) {
        UUID targetId = id != null ? id : UUID.randomUUID();
        String displayName = (name != null && !name.isBlank()) ? capLength(name.trim(), 160) : "Imported Texture Pack";
        String color = validateColorHex(baseColorHex, "#6b7280");
        double roughness = validateUnitFactor(roughnessFactor, 0.75, "roughnessFactor");
        double metalness = validateUnitFactor(metalnessFactor, 0.15, "metalnessFactor");
        double thermal = validateUnitFactor(thermalHeatLevel, 0.35, "thermalHeatLevel");
        Instant now = Instant.now();

        TexturePackEntity entity = textureRepo.findById(targetId)
                .map(existing -> {
                    existing.setName(displayName);
                    existing.setDescription(blankToNull(description));
                    if (category != null) {
                        existing.setCategory(category);
                    }
                    existing.setBaseColorHex(color);
                    existing.setRoughnessFactor(roughness);
                    existing.setMetalnessFactor(metalness);
                    existing.setThermalHeatLevel(thermal);
                    existing.setUpdatedAt(now);
                    return existing;
                })
                .orElseGet(() -> new TexturePackEntity(
                        targetId,
                        displayName,
                        blankToNull(description),
                        category == null ? TextureCategory.CAMO : category,
                        color,
                        roughness,
                        metalness,
                        thermal,
                        currentUsername(),
                        now
                ));

        if (mapBytes != null) {
            for (Map.Entry<TextureMapSlot, byte[]> entry : mapBytes.entrySet()) {
                TextureMapSlot slot = entry.getKey();
                byte[] bytes = entry.getValue();
                if (slot == null || bytes == null || bytes.length == 0) {
                    continue;
                }
                if (bytes.length > MAX_TEXTURE_BYTES) {
                    throw new ValidationException("TEXTURE_TOO_LARGE", "Texture map exceeds 25 MB limit");
                }
                String relPath = storageService.saveTextureMap(targetId, slot, bytes, entity.getMapPath(slot));
                entity.setMapPath(slot, relPath);
            }
        }

        return toTextureDto(textureRepo.save(entity));
    }

    @Override
    @Transactional
    public MaterialPresetDto upsertPresetFromPack(
            UUID id,
            UUID modelId,
            String name,
            Map<String, SlotMaterialOverride> slotOverrides,
            boolean defaultPreset
    ) {
        if (modelId == null || !modelRepo.existsById(modelId)) {
            throw new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + modelId);
        }
        UUID targetId = id != null ? id : UUID.randomUUID();
        String displayName = (name != null && !name.isBlank()) ? capLength(name.trim(), 160) : "Default";
        Map<String, SlotMaterialOverride> sanitized = sanitizeAndValidateOverrides(slotOverrides);
        Instant now = Instant.now();

        MaterialPresetEntity entity = presetRepo.findById(targetId)
                .map(existing -> {
                    existing.setName(displayName);
                    existing.setSlotOverrides(sanitized);
                    existing.setDefaultPreset(defaultPreset);
                    existing.setUpdatedAt(now);
                    return existing;
                })
                .orElseGet(() -> new MaterialPresetEntity(
                        targetId,
                        modelId,
                        displayName,
                        sanitized,
                        defaultPreset,
                        now
                ));

        MaterialPresetEntity saved = presetRepo.save(entity);
        if (saved.isDefaultPreset()) {
            presetRepo.clearDefaultForModelExcept(saved.getModelId(), saved.getId());
        }
        return toPresetDto(saved);
    }

    // ==================== Models ====================

    @Transactional(readOnly = true)
    public List<ModelAssetDto> listModels(AssetCategory category, String query, DamageState damageState) {
        String q = normalize(query);
        return modelRepo.findAllByOrderByUpdatedAtDesc().stream()
                .filter(m -> category == null || m.getCategory() == category)
                .filter(m -> damageState == null || m.getDamageState() == damageState)
                .filter(m -> matchesModelQuery(m, q))
                .map(AssetsService::toModelDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public ModelAssetDto getModel(UUID id) {
        return modelRepo.findById(id)
                .map(AssetsService::toModelDto)
                .orElseThrow(() -> new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + id));
    }

    @Transactional
    public ModelAssetDto uploadModel(
            MultipartFile file,
            String name,
            AssetCategory category,
            DamageState damageState,
            String ipAddress
    ) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("EMPTY_MODEL_FILE", "Uploaded 3D model file is empty");
        }
        if (file.getSize() > MAX_MODEL_BYTES) {
            throw new ValidationException("MODEL_TOO_LARGE", "3D model exceeds maximum allowed size of 100 MB");
        }
        String originalFilename = storageService.sanitizeOriginalFilename(file.getOriginalFilename());
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ValidationException("FILE_READ_ERROR", "Failed to read uploaded model file");
        }
        return persistNewModel(bytes, originalFilename, name, category, damageState, "ASSET_MODEL_UPLOADED", ipAddress);
    }

    @Transactional
    public ModelAssetDto importModelFromUrl(
            String rawUrl,
            String name,
            AssetCategory category,
            DamageState damageState,
            String ipAddress
    ) {
        URI uri = parseAndValidateHttpUri(rawUrl);
        byte[] bytes = downloadBounded(uri, MAX_MODEL_BYTES);
        String originalFilename = inferModelFilename(uri, bytes);
        return persistNewModel(bytes, originalFilename, name, category, damageState, "ASSET_MODEL_IMPORTED_URL", ipAddress);
    }

    @Transactional
    public ModelAssetDto updateModel(
            UUID id,
            String name,
            AssetCategory category,
            DamageState damageState,
            Double scale,
            Double rotationOffsetDeg,
            Double pivotY,
            NodeMapping nodeMapping,
            HitboxSpec hitbox,
            UUID intactAssetId,
            Boolean clearIntactAssetId,
            UUID damagedAssetId,
            Boolean clearDamagedAssetId,
            UUID destroyedAssetId,
            Boolean clearDestroyedAssetId,
            List<String> tags,
            String ipAddress
    ) {
        ModelAssetEntity entity = modelRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + id));

        if (name != null && !name.isBlank()) {
            entity.setName(name.trim());
        }
        if (category != null) {
            entity.setCategory(category);
        }
        if (damageState != null) {
            entity.setDamageState(damageState);
        }
        if (scale != null) {
            if (!Double.isFinite(scale) || scale <= 0.001 || scale > 1000.0) {
                throw new ValidationException("INVALID_SCALE", "Model scale must be between 0.001 and 1000.0");
            }
            entity.setScale(scale);
        }
        if (rotationOffsetDeg != null) {
            if (!Double.isFinite(rotationOffsetDeg) || rotationOffsetDeg < -360.0 || rotationOffsetDeg > 360.0) {
                throw new ValidationException("INVALID_ROTATION", "Rotation offset must be between -360 and 360 degrees");
            }
            entity.setRotationOffsetDeg(rotationOffsetDeg);
        }
        if (pivotY != null) {
            if (!Double.isFinite(pivotY) || pivotY < -1000.0 || pivotY > 1000.0) {
                throw new ValidationException("INVALID_PIVOT", "pivotY must be a finite value between -1000 and 1000");
            }
            entity.setPivotY(pivotY);
        }
        if (nodeMapping != null) {
            entity.setNodeMapping(sanitizeNodeMapping(nodeMapping));
        }
        if (hitbox != null) {
            validateHitbox(hitbox);
            entity.setHitbox(hitbox);
        }
        if (Boolean.TRUE.equals(clearIntactAssetId)) {
            entity.setIntactAssetId(null);
        } else if (intactAssetId != null) {
            verifyLinkedModelExists(intactAssetId);
            entity.setIntactAssetId(intactAssetId);
        }
        if (Boolean.TRUE.equals(clearDamagedAssetId)) {
            entity.setDamagedAssetId(null);
        } else if (damagedAssetId != null) {
            verifyLinkedModelExists(damagedAssetId);
            entity.setDamagedAssetId(damagedAssetId);
        }
        if (Boolean.TRUE.equals(clearDestroyedAssetId)) {
            entity.setDestroyedAssetId(null);
        } else if (destroyedAssetId != null) {
            verifyLinkedModelExists(destroyedAssetId);
            entity.setDestroyedAssetId(destroyedAssetId);
        }
        if (tags != null) {
            entity.setTags(sanitizeTags(tags));
        }
        entity.setUpdatedAt(Instant.now());

        ModelAssetEntity saved = modelRepo.save(entity);
        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_MODEL_UPDATED",
                "MODEL_ASSET",
                saved.getId().toString(),
                Map.of("name", saved.getName(), "category", saved.getCategory().name()),
                ipAddress
        ));
        return toModelDto(saved);
    }

    @Transactional
    public void deleteModel(UUID id, String ipAddress) {
        ModelAssetEntity entity = modelRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + id));
        String thumbnailPath = entity.getThumbnailPath();
        String name = entity.getName();

        modelRepo.clearIntactReferences(id);
        modelRepo.clearDamagedReferences(id);
        modelRepo.clearDestroyedReferences(id);
        presetRepo.deleteByModelId(id);
        modelRepo.delete(entity);

        storageService.deleteModelFiles(id, thumbnailPath);

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_MODEL_DELETED",
                "MODEL_ASSET",
                id.toString(),
                Map.of("name", name),
                ipAddress
        ));
    }

    @Transactional(readOnly = true)
    public ModelFilePayload loadModelFile(UUID id) {
        ModelAssetEntity entity = modelRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + id));
        AssetStorageService.LoadedResource loaded = storageService.loadResource(
                entity.getGlbPath(), AssetStorageService.MEDIA_GLB);
        return new ModelFilePayload(loaded.resource(), loaded.mediaType(), entity.getOriginalFilename(), entity.getSha256());
    }

    @Transactional
    public ModelAssetDto uploadThumbnail(UUID id, MultipartFile file, String ipAddress) {
        ModelAssetEntity entity = modelRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + id));
        if (file == null || file.isEmpty()) {
            throw new ValidationException("EMPTY_THUMBNAIL", "Thumbnail file is empty");
        }
        if (file.getSize() > MAX_THUMBNAIL_BYTES) {
            throw new ValidationException("THUMBNAIL_TOO_LARGE", "Thumbnail exceeds 10 MB limit");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ValidationException("FILE_READ_ERROR", "Failed to read thumbnail file");
        }

        String relPath = storageService.saveThumbnail(id, bytes, entity.getThumbnailPath());
        entity.setThumbnailPath(relPath);
        entity.setUpdatedAt(Instant.now());
        ModelAssetEntity saved = modelRepo.save(entity);

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_MODEL_THUMBNAIL_UPDATED",
                "MODEL_ASSET",
                id.toString(),
                Map.of("name", saved.getName()),
                ipAddress
        ));
        return toModelDto(saved);
    }

    @Transactional(readOnly = true)
    public AssetStorageService.LoadedResource loadModelThumbnail(UUID id) {
        ModelAssetEntity entity = modelRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + id));
        if (entity.getThumbnailPath() == null || entity.getThumbnailPath().isBlank()) {
            throw new ResourceNotFoundException("THUMBNAIL_NOT_FOUND", "Model has no thumbnail: " + id);
        }
        return storageService.loadResource(entity.getThumbnailPath(), org.springframework.http.MediaType.IMAGE_PNG);
    }

    // ==================== Texture Packs ====================

    @Transactional(readOnly = true)
    public List<TexturePackDto> listTextures(TextureCategory category, String query) {
        String q = normalize(query);
        return textureRepo.findAllByOrderByUpdatedAtDesc().stream()
                .filter(t -> category == null || t.getCategory() == category)
                .filter(t -> q.isEmpty()
                        || normalize(t.getName()).contains(q)
                        || normalize(t.getDescription()).contains(q))
                .map(AssetsService::toTextureDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public TexturePackDto getTexture(UUID id) {
        return textureRepo.findById(id)
                .map(AssetsService::toTextureDto)
                .orElseThrow(() -> new ResourceNotFoundException("TEXTURE_NOT_FOUND", "Texture pack not found: " + id));
    }

    @Transactional
    public TexturePackDto createTexture(
            String name,
            String description,
            TextureCategory category,
            String baseColorHex,
            Double roughnessFactor,
            Double metalnessFactor,
            Double thermalHeatLevel,
            String ipAddress
    ) {
        String color = validateColorHex(baseColorHex, "#6b7280");
        double roughness = validateUnitFactor(roughnessFactor, 0.75, "roughnessFactor");
        double metalness = validateUnitFactor(metalnessFactor, 0.15, "metalnessFactor");
        double thermal = validateUnitFactor(thermalHeatLevel, 0.35, "thermalHeatLevel");

        Instant now = Instant.now();
        TexturePackEntity saved = textureRepo.save(new TexturePackEntity(
                UUID.randomUUID(),
                name.trim(),
                blankToNull(description),
                category == null ? TextureCategory.CAMO : category,
                color,
                roughness,
                metalness,
                thermal,
                currentUsername(),
                now
        ));

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_TEXTURE_CREATED",
                "TEXTURE_PACK",
                saved.getId().toString(),
                Map.of("name", saved.getName(), "category", saved.getCategory().name()),
                ipAddress
        ));
        return toTextureDto(saved);
    }

    @Transactional
    public TexturePackDto updateTexture(
            UUID id,
            String name,
            String description,
            TextureCategory category,
            String baseColorHex,
            Double roughnessFactor,
            Double metalnessFactor,
            Double thermalHeatLevel,
            String ipAddress
    ) {
        TexturePackEntity entity = textureRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TEXTURE_NOT_FOUND", "Texture pack not found: " + id));

        if (name != null && !name.isBlank()) {
            entity.setName(name.trim());
        }
        if (description != null) {
            entity.setDescription(blankToNull(description));
        }
        if (category != null) {
            entity.setCategory(category);
        }
        if (baseColorHex != null) {
            entity.setBaseColorHex(validateColorHex(baseColorHex, entity.getBaseColorHex()));
        }
        if (roughnessFactor != null) {
            entity.setRoughnessFactor(validateUnitFactor(roughnessFactor, entity.getRoughnessFactor(), "roughnessFactor"));
        }
        if (metalnessFactor != null) {
            entity.setMetalnessFactor(validateUnitFactor(metalnessFactor, entity.getMetalnessFactor(), "metalnessFactor"));
        }
        if (thermalHeatLevel != null) {
            entity.setThermalHeatLevel(validateUnitFactor(thermalHeatLevel, entity.getThermalHeatLevel(), "thermalHeatLevel"));
        }
        entity.setUpdatedAt(Instant.now());

        TexturePackEntity saved = textureRepo.save(entity);
        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_TEXTURE_UPDATED",
                "TEXTURE_PACK",
                saved.getId().toString(),
                Map.of("name", saved.getName()),
                ipAddress
        ));
        return toTextureDto(saved);
    }

    @Transactional
    public TexturePackDto uploadTextureMap(UUID id, String slotRaw, MultipartFile file, String ipAddress) {
        TexturePackEntity entity = textureRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TEXTURE_NOT_FOUND", "Texture pack not found: " + id));
        TextureMapSlot slot = TextureMapSlot.fromPathSegment(slotRaw);

        if (file == null || file.isEmpty()) {
            throw new ValidationException("EMPTY_TEXTURE_FILE", "Uploaded texture map file is empty");
        }
        if (file.getSize() > MAX_TEXTURE_BYTES) {
            throw new ValidationException("TEXTURE_TOO_LARGE", "Texture map exceeds 25 MB limit");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ValidationException("FILE_READ_ERROR", "Failed to read texture map file");
        }

        String relPath = storageService.saveTextureMap(id, slot, bytes, entity.getMapPath(slot));
        entity.setMapPath(slot, relPath);
        entity.setUpdatedAt(Instant.now());
        TexturePackEntity saved = textureRepo.save(entity);

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_TEXTURE_MAP_UPLOADED",
                "TEXTURE_PACK",
                saved.getId().toString(),
                Map.of("name", saved.getName(), "slot", slot.key()),
                ipAddress
        ));
        return toTextureDto(saved);
    }

    @Transactional(readOnly = true)
    public AssetStorageService.LoadedResource loadTextureMap(UUID id, String slotRaw) {
        TexturePackEntity entity = textureRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TEXTURE_NOT_FOUND", "Texture pack not found: " + id));
        TextureMapSlot slot = TextureMapSlot.fromPathSegment(slotRaw);
        String relPath = entity.getMapPath(slot);
        if (relPath == null || relPath.isBlank()) {
            throw new ResourceNotFoundException("TEXTURE_MAP_NOT_FOUND",
                    "Texture pack '" + id + "' has no map uploaded for slot '" + slot.key() + "'");
        }
        return storageService.loadResource(relPath, org.springframework.http.MediaType.IMAGE_PNG);
    }

    @Transactional
    public void deleteTexture(UUID id, String ipAddress) {
        TexturePackEntity entity = textureRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TEXTURE_NOT_FOUND", "Texture pack not found: " + id));
        String name = entity.getName();
        textureRepo.delete(entity);
        storageService.deleteTextureFiles(id);

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_TEXTURE_DELETED",
                "TEXTURE_PACK",
                id.toString(),
                Map.of("name", name),
                ipAddress
        ));
    }

    // ==================== Material Presets ====================

    @Transactional
    public MaterialPresetDto createPreset(
            UUID modelId,
            String name,
            Map<String, SlotMaterialOverride> slotOverrides,
            boolean isDefault,
            String ipAddress
    ) {
        if (!modelRepo.existsById(modelId)) {
            throw new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + modelId);
        }
        Map<String, SlotMaterialOverride> sanitized = sanitizeAndValidateOverrides(slotOverrides);
        UUID presetId = UUID.randomUUID();
        Instant now = Instant.now();

        MaterialPresetEntity saved = presetRepo.save(new MaterialPresetEntity(
                presetId,
                modelId,
                name.trim(),
                sanitized,
                isDefault,
                now
        ));
        if (isDefault) {
            presetRepo.clearDefaultForModelExcept(modelId, saved.getId());
        }

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_PRESET_CREATED",
                "MATERIAL_PRESET",
                saved.getId().toString(),
                Map.of("modelId", modelId.toString(), "name", saved.getName()),
                ipAddress
        ));
        return toPresetDto(saved);
    }

    @Transactional
    public MaterialPresetDto updatePreset(
            UUID presetId,
            String name,
            Map<String, SlotMaterialOverride> slotOverrides,
            Boolean isDefault,
            String ipAddress
    ) {
        MaterialPresetEntity entity = presetRepo.findById(presetId)
                .orElseThrow(() -> new ResourceNotFoundException("PRESET_NOT_FOUND", "Material preset not found: " + presetId));

        if (name != null && !name.isBlank()) {
            entity.setName(name.trim());
        }
        if (slotOverrides != null) {
            entity.setSlotOverrides(sanitizeAndValidateOverrides(slotOverrides));
        }
        if (isDefault != null) {
            entity.setDefaultPreset(isDefault);
        }
        entity.setUpdatedAt(Instant.now());

        MaterialPresetEntity saved = presetRepo.save(entity);
        if (saved.isDefaultPreset()) {
            presetRepo.clearDefaultForModelExcept(saved.getModelId(), saved.getId());
        }

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_PRESET_UPDATED",
                "MATERIAL_PRESET",
                saved.getId().toString(),
                Map.of("modelId", saved.getModelId().toString(), "name", saved.getName()),
                ipAddress
        ));
        return toPresetDto(saved);
    }

    @Transactional
    public void deletePreset(UUID presetId, String ipAddress) {
        MaterialPresetEntity entity = presetRepo.findById(presetId)
                .orElseThrow(() -> new ResourceNotFoundException("PRESET_NOT_FOUND", "Material preset not found: " + presetId));
        String name = entity.getName();
        UUID modelId = entity.getModelId();
        presetRepo.delete(entity);

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "ASSET_PRESET_DELETED",
                "MATERIAL_PRESET",
                presetId.toString(),
                Map.of("modelId", modelId.toString(), "name", name),
                ipAddress
        ));
    }

    // ==================== Internal Helpers ====================

    private ModelAssetDto persistNewModel(
            byte[] bytes,
            String originalFilename,
            String requestedName,
            AssetCategory category,
            DamageState damageState,
            String auditAction,
            String ipAddress
    ) {
        GltfMetadataParser.ParsedGltf parsed = gltfParser.parseAndValidate(bytes, originalFilename);
        UUID modelId = UUID.randomUUID();
        String sha256 = storageService.sha256Hex(bytes);
        String relativePath = storageService.saveModelFile(modelId, originalFilename, parsed.format(), bytes);

        String displayName = (requestedName != null && !requestedName.isBlank())
                ? requestedName.trim()
                : stripExtension(originalFilename);
        if (displayName.length() > 160) {
            displayName = displayName.substring(0, 160);
        }

        Instant now = Instant.now();
        ModelAssetEntity saved = modelRepo.save(new ModelAssetEntity(
                modelId,
                displayName,
                category == null ? AssetCategory.OTHER : category,
                damageState == null ? DamageState.INTACT : damageState,
                relativePath,
                originalFilename,
                bytes.length,
                sha256,
                parsed.polygonCount(),
                parsed.meshCount(),
                parsed.materialSlots(),
                parsed.nodeNames(),
                null,
                1.0,
                0.0,
                0.0,
                NodeMapping.empty(),
                parsed.estimatedHitbox(),
                List.of(),
                currentUsername(),
                now
        ));

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                auditAction,
                "MODEL_ASSET",
                saved.getId().toString(),
                Map.of(
                        "name", saved.getName(),
                        "filename", saved.getOriginalFilename(),
                        "sizeBytes", saved.getFileSizeBytes()
                ),
                ipAddress
        ));
        return toModelDto(saved);
    }

    private URI parseAndValidateHttpUri(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new ValidationException("INVALID_URL", "Import URL must not be blank");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("INVALID_URL", "Malformed import URL: " + ex.getMessage());
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new ValidationException("INVALID_URL_SCHEME", "Only http and https URLs are supported for model import");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new ValidationException("INVALID_URL", "Import URL must include a valid host");
        }
        return uri;
    }

    private byte[] downloadBounded(URI uri, long maxBytes) {
        HttpRequest req = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", "TALOS-AssetImporter/1.0")
                .build();
        try {
            HttpResponse<InputStream> response = httpClient.send(req, HttpResponse.BodyHandlers.ofInputStream());
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                try (InputStream ignored = response.body()) {
                    // close stream cleanly
                }
                throw new ValidationException("IMPORT_URL_HTTP_ERROR", "Remote server returned HTTP " + status);
            }
            try (InputStream in = response.body(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[16384];
                long total = 0;
                int read;
                while ((read = in.read(buffer)) != -1) {
                    total += read;
                    if (total > maxBytes) {
                        throw new ValidationException("MODEL_TOO_LARGE", "Remote 3D model exceeds 100 MB limit");
                    }
                    out.write(buffer, 0, read);
                }
                return out.toByteArray();
            }
        } catch (ValidationException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ValidationException("IMPORT_URL_INTERRUPTED", "Model download interrupted");
        } catch (IOException ex) {
            throw new ValidationException("IMPORT_URL_FAILED", "Failed to download model from URL: " + ex.getMessage());
        }
    }

    private String inferModelFilename(URI uri, byte[] bytes) {
        String path = uri.getPath();
        String candidate = "";
        if (path != null && !path.isBlank()) {
            int slash = path.lastIndexOf('/');
            candidate = slash >= 0 ? path.substring(slash + 1) : path;
        }
        candidate = candidate.replaceAll("[^a-zA-Z0-9._-]", "_");
        String lower = candidate.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".glb") || lower.endsWith(".gltf")) {
            return storageService.sanitizeOriginalFilename(candidate);
        }
        boolean looksGlb = bytes.length >= 4
                && bytes[0] == 0x67 && bytes[1] == 0x6C && bytes[2] == 0x54 && bytes[3] == 0x46;
        String base = candidate.isBlank() ? "imported_model" : stripExtension(candidate);
        return storageService.sanitizeOriginalFilename(base + (looksGlb ? ".glb" : ".gltf"));
    }

    private void verifyLinkedModelExists(UUID linkedId) {
        if (!modelRepo.existsById(linkedId)) {
            throw new ResourceNotFoundException("LINKED_MODEL_NOT_FOUND", "Referenced damage-state model not found: " + linkedId);
        }
    }

    private Map<String, SlotMaterialOverride> sanitizeAndValidateOverrides(Map<String, SlotMaterialOverride> raw) {
        Map<String, SlotMaterialOverride> result = new LinkedHashMap<>();
        if (raw == null) return result;
        for (Map.Entry<String, SlotMaterialOverride> entry : raw.entrySet()) {
            String slotKey = entry.getKey() == null ? "" : entry.getKey().trim();
            SlotMaterialOverride ov = entry.getValue();
            if (slotKey.isEmpty() || ov == null) continue;
            if (ov.texturePackId() != null && !textureRepo.existsById(ov.texturePackId())) {
                throw new ResourceNotFoundException("TEXTURE_NOT_FOUND",
                        "Referenced texture pack not found: " + ov.texturePackId());
            }
            String color = ov.colorHex() != null && !ov.colorHex().isBlank()
                    ? validateColorHex(ov.colorHex(), null) : null;
            Double roughness = ov.roughness() != null
                    ? validateUnitFactor(ov.roughness(), 0.75, "slotOverrides." + slotKey + ".roughness") : null;
            Double metalness = ov.metalness() != null
                    ? validateUnitFactor(ov.metalness(), 0.15, "slotOverrides." + slotKey + ".metalness") : null;
            Double thermal = ov.thermalHeat() != null
                    ? validateUnitFactor(ov.thermalHeat(), 0.35, "slotOverrides." + slotKey + ".thermalHeat") : null;
            result.put(slotKey, new SlotMaterialOverride(ov.texturePackId(), color, roughness, metalness, thermal));
        }
        return result;
    }

    private static void validateHitbox(HitboxSpec hitbox) {
        if (!Double.isFinite(hitbox.width()) || hitbox.width() <= 0 || hitbox.width() > 500) {
            throw new ValidationException("INVALID_HITBOX", "Hitbox width must be > 0 and <= 500 m");
        }
        if (!Double.isFinite(hitbox.length()) || hitbox.length() <= 0 || hitbox.length() > 500) {
            throw new ValidationException("INVALID_HITBOX", "Hitbox length must be > 0 and <= 500 m");
        }
        if (!Double.isFinite(hitbox.height()) || hitbox.height() <= 0 || hitbox.height() > 500) {
            throw new ValidationException("INVALID_HITBOX", "Hitbox height must be > 0 and <= 500 m");
        }
        if (!Double.isFinite(hitbox.centerY()) || hitbox.centerY() < -500 || hitbox.centerY() > 500) {
            throw new ValidationException("INVALID_HITBOX", "Hitbox centerY must be between -500 and 500 m");
        }
    }

    private static NodeMapping sanitizeNodeMapping(NodeMapping raw) {
        List<String> rotors = raw.rotorNodes() == null ? List.of() : raw.rotorNodes().stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .limit(16)
                .toList();
        return new NodeMapping(
                blankToNull(raw.turretNode()),
                blankToNull(raw.barrelNode()),
                rotors,
                blankToNull(raw.muzzlePoint()),
                blankToNull(raw.opticsPoint())
        );
    }

    private static String validateColorHex(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String trimmed = raw.trim();
        if (!HEX_COLOR.matcher(trimmed).matches()) {
            throw new ValidationException("INVALID_COLOR_HEX", "Color must be a valid hex string like #5d664f");
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private static double validateUnitFactor(Double value, double fallback, String fieldName) {
        if (value == null) return fallback;
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new ValidationException("INVALID_FACTOR", fieldName + " must be between 0.0 and 1.0");
        }
        return value;
    }

    private static List<String> sanitizeTags(List<String> raw) {
        if (raw == null) return List.of();
        return raw.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(String::trim)
                .distinct()
                .limit(20)
                .toList();
    }

    private static boolean matchesModelQuery(ModelAssetEntity m, String q) {
        if (q.isEmpty()) return true;
        if (normalize(m.getName()).contains(q)) return true;
        if (normalize(m.getOriginalFilename()).contains(q)) return true;
        return m.getTags().stream().anyMatch(t -> normalize(t).contains(q));
    }

    private String currentUsername() {
        return currentUserProvider.currentUser().map(AuthenticatedUser::username).orElse("system");
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private static String stripExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(0, dot) : filename;
    }

    private static String capLength(String value, int maxLen) {
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }

    public static ModelAssetDto toModelDto(ModelAssetEntity e) {
        String idStr = e.getId().toString();
        return new ModelAssetDto(
                e.getId(),
                e.getName(),
                e.getCategory(),
                e.getDamageState(),
                e.getOriginalFilename(),
                e.getFileSizeBytes(),
                e.getSha256(),
                "/api/v1/assets/models/" + idStr + "/file",
                e.getThumbnailPath() != null ? "/api/v1/assets/models/" + idStr + "/thumbnail" : null,
                e.getPolygonCount(),
                e.getMeshCount(),
                List.copyOf(e.getMaterialSlots()),
                List.copyOf(e.getNodeNames()),
                e.getScale(),
                e.getRotationOffsetDeg(),
                e.getPivotY(),
                e.getNodeMapping() == null ? NodeMapping.empty() : e.getNodeMapping(),
                e.getHitbox() == null ? HitboxSpec.defaultSpec() : e.getHitbox(),
                e.getIntactAssetId(),
                e.getDamagedAssetId(),
                e.getDestroyedAssetId(),
                List.copyOf(e.getTags()),
                e.getCreatedBy(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }

    public static TexturePackDto toTextureDto(TexturePackEntity e) {
        String base = "/api/v1/assets/textures/" + e.getId() + "/maps/";
        return new TexturePackDto(
                e.getId(),
                e.getName(),
                e.getDescription(),
                e.getCategory(),
                e.getAlbedoPath() != null ? base + TextureMapSlot.ALBEDO.key() : null,
                e.getNormalPath() != null ? base + TextureMapSlot.NORMAL.key() : null,
                e.getRoughnessMetalnessPath() != null ? base + TextureMapSlot.ROUGHNESS_METALNESS.key() : null,
                e.getThermalPath() != null ? base + TextureMapSlot.THERMAL.key() : null,
                e.getBaseColorHex(),
                e.getRoughnessFactor(),
                e.getMetalnessFactor(),
                e.getThermalHeatLevel(),
                e.getCreatedBy(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }

    public static MaterialPresetDto toPresetDto(MaterialPresetEntity e) {
        return new MaterialPresetDto(
                e.getId(),
                e.getModelId(),
                e.getName(),
                Map.copyOf(e.getSlotOverrides()),
                e.isDefaultPreset(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }

    public record ModelFilePayload(
            org.springframework.core.io.Resource resource,
            org.springframework.http.MediaType mediaType,
            String originalFilename,
            String sha256
    ) {
    }
}
