package ua.talos.assets.internal.web;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ua.talos.assets.api.AssetCategory;
import ua.talos.assets.api.DamageState;
import ua.talos.assets.api.HitboxSpec;
import ua.talos.assets.api.MaterialPresetDto;
import ua.talos.assets.api.ModelAssetDto;
import ua.talos.assets.api.NodeMapping;
import ua.talos.assets.api.SlotMaterialOverride;
import ua.talos.assets.api.TextureCategory;
import ua.talos.assets.api.TexturePackDto;
import ua.talos.assets.internal.service.AssetStorageService;
import ua.talos.assets.internal.service.AssetsService;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/assets")
public class AssetsController {

    private final AssetsService assetsService;

    public AssetsController(AssetsService assetsService) {
        this.assetsService = assetsService;
    }

    // ==================== 3D Models ====================

    @GetMapping("/models")
    public List<ModelAssetDto> listModels(
            @RequestParam(required = false) AssetCategory category,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) DamageState damageState
    ) {
        return assetsService.listModels(category, q, damageState);
    }

    @GetMapping("/models/{id}")
    public ModelAssetDto getModel(@PathVariable UUID id) {
        return assetsService.getModel(id);
    }

    @PostMapping(value = "/models", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public ModelAssetDto uploadModel(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "category", required = false, defaultValue = "OTHER") AssetCategory category,
            @RequestParam(value = "damageState", required = false, defaultValue = "INTACT") DamageState damageState,
            HttpServletRequest servletRequest
    ) {
        return assetsService.uploadModel(file, name, category, damageState, servletRequest.getRemoteAddr());
    }

    @PostMapping("/models/import-url")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public ModelAssetDto importModelFromUrl(
            @Valid @RequestBody ImportUrlRequest request,
            HttpServletRequest servletRequest
    ) {
        return assetsService.importModelFromUrl(
                request.url(),
                request.name(),
                request.category(),
                request.damageState(),
                servletRequest.getRemoteAddr()
        );
    }

    @PatchMapping("/models/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public ModelAssetDto updateModel(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateModelRequest request,
            HttpServletRequest servletRequest
    ) {
        return assetsService.updateModel(
                id,
                request.name(),
                request.category(),
                request.damageState(),
                request.scale(),
                request.rotationOffsetDeg(),
                request.pivotY(),
                request.nodeMapping(),
                request.hitbox(),
                request.intactAssetId(),
                request.clearIntactAssetId(),
                request.damagedAssetId(),
                request.clearDamagedAssetId(),
                request.destroyedAssetId(),
                request.clearDestroyedAssetId(),
                request.tags(),
                servletRequest.getRemoteAddr()
        );
    }

    @DeleteMapping("/models/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteModel(@PathVariable UUID id, HttpServletRequest servletRequest) {
        assetsService.deleteModel(id, servletRequest.getRemoteAddr());
    }

    @GetMapping("/models/{id}/file")
    public ResponseEntity<Resource> downloadModelFile(@PathVariable UUID id) {
        AssetsService.ModelFilePayload payload = assetsService.loadModelFile(id);
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(payload.originalFilename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(payload.mediaType())
                .eTag("\"" + payload.sha256() + "\"")
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(payload.resource());
    }

    @PostMapping(value = "/models/{id}/thumbnail", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public ModelAssetDto uploadThumbnail(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest servletRequest
    ) {
        return assetsService.uploadThumbnail(id, file, servletRequest.getRemoteAddr());
    }

    @GetMapping("/models/{id}/thumbnail")
    public ResponseEntity<Resource> getThumbnail(@PathVariable UUID id) {
        AssetStorageService.LoadedResource loaded = assetsService.loadModelThumbnail(id);
        return ResponseEntity.ok()
                .contentType(loaded.mediaType())
                .cacheControl(CacheControl.noCache())
                .body(loaded.resource());
    }

    // ==================== Texture Packs ====================

    @GetMapping("/textures")
    public List<TexturePackDto> listTextures(
            @RequestParam(required = false) TextureCategory category,
            @RequestParam(required = false) String q
    ) {
        return assetsService.listTextures(category, q);
    }

    @GetMapping("/textures/{id}")
    public TexturePackDto getTexture(@PathVariable UUID id) {
        return assetsService.getTexture(id);
    }

    @PostMapping("/textures")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public TexturePackDto createTexture(
            @Valid @RequestBody CreateTextureRequest request,
            HttpServletRequest servletRequest
    ) {
        return assetsService.createTexture(
                request.name(),
                request.description(),
                request.category(),
                request.baseColorHex(),
                request.roughnessFactor(),
                request.metalnessFactor(),
                request.thermalHeatLevel(),
                servletRequest.getRemoteAddr()
        );
    }

    @PatchMapping("/textures/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public TexturePackDto updateTexture(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTextureRequest request,
            HttpServletRequest servletRequest
    ) {
        return assetsService.updateTexture(
                id,
                request.name(),
                request.description(),
                request.category(),
                request.baseColorHex(),
                request.roughnessFactor(),
                request.metalnessFactor(),
                request.thermalHeatLevel(),
                servletRequest.getRemoteAddr()
        );
    }

    @PostMapping(value = "/textures/{id}/maps/{slot}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public TexturePackDto uploadTextureMap(
            @PathVariable UUID id,
            @PathVariable String slot,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest servletRequest
    ) {
        return assetsService.uploadTextureMap(id, slot, file, servletRequest.getRemoteAddr());
    }

    @GetMapping("/textures/{id}/maps/{slot}")
    public ResponseEntity<Resource> getTextureMap(
            @PathVariable UUID id,
            @PathVariable String slot
    ) {
        AssetStorageService.LoadedResource loaded = assetsService.loadTextureMap(id, slot);
        return ResponseEntity.ok()
                .contentType(loaded.mediaType())
                .cacheControl(CacheControl.noCache())
                .body(loaded.resource());
    }

    @DeleteMapping("/textures/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteTexture(@PathVariable UUID id, HttpServletRequest servletRequest) {
        assetsService.deleteTexture(id, servletRequest.getRemoteAddr());
    }

    // ==================== Material Presets ====================

    @GetMapping("/models/{modelId}/presets")
    public List<MaterialPresetDto> listPresets(@PathVariable UUID modelId) {
        return assetsService.listPresetsForModel(modelId);
    }

    @PostMapping("/models/{modelId}/presets")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public MaterialPresetDto createPreset(
            @PathVariable UUID modelId,
            @Valid @RequestBody CreatePresetRequest request,
            HttpServletRequest servletRequest
    ) {
        return assetsService.createPreset(
                modelId,
                request.name(),
                request.slotOverrides(),
                Boolean.TRUE.equals(request.isDefault()),
                servletRequest.getRemoteAddr()
        );
    }

    @PutMapping("/presets/{presetId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public MaterialPresetDto updatePreset(
            @PathVariable UUID presetId,
            @Valid @RequestBody UpdatePresetRequest request,
            HttpServletRequest servletRequest
    ) {
        return assetsService.updatePreset(
                presetId,
                request.name(),
                request.slotOverrides(),
                request.isDefault(),
                servletRequest.getRemoteAddr()
        );
    }

    @DeleteMapping("/presets/{presetId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deletePreset(@PathVariable UUID presetId, HttpServletRequest servletRequest) {
        assetsService.deletePreset(presetId, servletRequest.getRemoteAddr());
    }

    // ==================== Request Records ====================

    public record ImportUrlRequest(
            @NotBlank @Size(max = 2048) String url,
            @Size(max = 160) String name,
            AssetCategory category,
            DamageState damageState
    ) {
    }

    public record UpdateModelRequest(
            @Size(max = 160) String name,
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
            List<String> tags
    ) {
    }

    public record CreateTextureRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 512) String description,
            TextureCategory category,
            @Size(max = 16) String baseColorHex,
            Double roughnessFactor,
            Double metalnessFactor,
            Double thermalHeatLevel
    ) {
    }

    public record UpdateTextureRequest(
            @Size(max = 160) String name,
            @Size(max = 512) String description,
            TextureCategory category,
            @Size(max = 16) String baseColorHex,
            Double roughnessFactor,
            Double metalnessFactor,
            Double thermalHeatLevel
    ) {
    }

    public record CreatePresetRequest(
            @NotBlank @Size(max = 160) String name,
            Map<String, SlotMaterialOverride> slotOverrides,
            @JsonProperty("isDefault") @JsonAlias("defaultPreset") Boolean isDefault
    ) {
    }

    public record UpdatePresetRequest(
            @Size(max = 160) String name,
            Map<String, SlotMaterialOverride> slotOverrides,
            @JsonProperty("isDefault") @JsonAlias("defaultPreset") Boolean isDefault
    ) {
    }
}
