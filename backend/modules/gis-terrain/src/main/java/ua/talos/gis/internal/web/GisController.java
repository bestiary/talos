package ua.talos.gis.internal.web;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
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
import ua.talos.catalog.api.MobilityDomain;
import ua.talos.gis.api.BaseTileSourceDto;
import ua.talos.gis.api.ElevationSampleDto;
import ua.talos.gis.api.HeightmapGridDto;
import ua.talos.gis.api.LosResultDto;
import ua.talos.gis.api.MapObjectDto;
import ua.talos.gis.api.MapScalePreset;
import ua.talos.gis.api.MapSurfacePatchDto;
import ua.talos.gis.api.PathResultDto;
import ua.talos.gis.api.RadioHorizonResultDto;
import ua.talos.gis.api.SurfaceType;
import ua.talos.gis.api.TerrainBrushOp;
import ua.talos.gis.api.TerrainMapDto;
import ua.talos.gis.api.TileSourceCategory;
import ua.talos.gis.api.TileSourceKind;
import ua.talos.gis.api.ViewshedResultDto;
import ua.talos.gis.internal.service.GisService;
import ua.talos.gis.internal.service.TileProxyService;
import ua.talos.shared.api.ValidationException;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/gis")
public class GisController {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final GisService gisService;
    private final ObjectMapper objectMapper;

    public GisController(GisService gisService, ObjectMapper objectMapper) {
        this.gisService = gisService;
        this.objectMapper = objectMapper;
    }

    // ==================== Base Tile Sources ====================

    @GetMapping("/sources")
    public List<BaseTileSourceDto> listSources(
            @RequestParam(required = false) TileSourceKind kind,
            @RequestParam(required = false) TileSourceCategory category,
            @RequestParam(defaultValue = "false") boolean enabledOnly
    ) {
        return gisService.listTileSources(kind, category, enabledOnly);
    }

    @PostMapping("/sources")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public BaseTileSourceDto createSource(
            @Valid @RequestBody BaseTileSourceDto body,
            HttpServletRequest request
    ) {
        return gisService.createTileSource(body, request.getRemoteAddr());
    }

    @PutMapping("/sources/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public BaseTileSourceDto updateSource(
            @PathVariable UUID id,
            @Valid @RequestBody BaseTileSourceDto body,
            HttpServletRequest request
    ) {
        return gisService.updateTileSource(id, body, request.getRemoteAddr());
    }

    @DeleteMapping("/sources/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteSource(@PathVariable UUID id, HttpServletRequest request) {
        gisService.deleteTileSource(id, request.getRemoteAddr());
    }

    // ==================== Tile Proxy & Offline Archive Import ====================

    @GetMapping("/tiles/{sourceCode}/{z}/{x}/{y}")
    public ResponseEntity<byte[]> getTile(
            @PathVariable String sourceCode,
            @PathVariable int z,
            @PathVariable int x,
            @PathVariable int y
    ) {
        TileProxyService.TileResponse tile = gisService.getTile(sourceCode, z, x, y);
        return ResponseEntity.ok()
                .contentType(tile.mediaType())
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(86400)).cachePublic())
                .header("X-Talos-Cache", tile.cacheStatus())
                .body(tile.bytes());
    }

    @PostMapping(value = "/tiles/import-archive", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public TileProxyService.TileArchiveImportReport importTileArchive(
            @RequestParam("sourceCode") String sourceCode,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request
    ) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("EMPTY_TILE_ARCHIVE", "Uploaded tile archive file is empty");
        }
        try {
            return gisService.importTileArchive(sourceCode, file.getBytes(), request.getRemoteAddr());
        } catch (IOException ex) {
            throw new ValidationException("FILE_READ_ERROR", "Failed to read uploaded tile archive");
        }
    }

    // ==================== Terrain Maps ====================

    @GetMapping("/maps")
    public List<TerrainMapDto> listMaps() {
        return gisService.listMaps();
    }

    @GetMapping("/maps/{id}")
    public TerrainMapDto getMap(@PathVariable UUID id) {
        return gisService.getMap(id);
    }

    @PostMapping("/maps/extract")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public TerrainMapDto extractMap(
            @Valid @RequestBody ExtractMapRequest req,
            HttpServletRequest request
    ) {
        return gisService.extractMap(
                req.name(),
                req.description(),
                req.minLon(),
                req.minLat(),
                req.maxLon(),
                req.maxLat(),
                req.scalePreset(),
                req.demGridSize() != null ? req.demGridSize() : 129,
                req.fetchDem() == null || req.fetchDem(),
                req.fetchOsm() == null || req.fetchOsm(),
                req.basemapSourceCodes() != null ? req.basemapSourceCodes() : List.of(),
                Boolean.TRUE.equals(req.offlineMode()),
                Boolean.TRUE.equals(req.synchronous()),
                request.getRemoteAddr()
        );
    }

    @PatchMapping("/maps/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public TerrainMapDto updateMap(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateMapRequest req,
            HttpServletRequest request
    ) {
        return gisService.updateMap(id, req.name(), req.description(), request.getRemoteAddr());
    }

    @DeleteMapping("/maps/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteMap(@PathVariable UUID id, HttpServletRequest request) {
        gisService.deleteMap(id, request.getRemoteAddr());
    }

    // ==================== Heightmap, Terrain Brushes & Offline Imports ====================

    @GetMapping("/maps/{id}/heightmap")
    public HeightmapGridDto getHeightmap(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "1") int lod
    ) {
        return gisService.getHeightmap(id, lod);
    }

    @GetMapping(value = "/maps/{id}/basemap-texture", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> getMapBasemapTexture(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "esri-satellite") String source
    ) {
        byte[] png = gisService.getMapBasemapTexture(id, source);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(86400)).cachePublic())
                .body(png);
    }

    @PostMapping("/maps/{id}/reextract-osm")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public TerrainMapDto reextractOsm(@PathVariable UUID id, HttpServletRequest request) {
        return gisService.reextractOsm(id, request.getRemoteAddr());
    }

    @PostMapping("/maps/{id}/terrain/brush")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public TerrainMapDto applyTerrainBrush(
            @PathVariable UUID id,
            @Valid @RequestBody TerrainBrushRequest req,
            HttpServletRequest request
    ) {
        return gisService.applyTerrainBrush(
                id,
                req.op(),
                req.lon(),
                req.lat(),
                req.radiusM() != null ? req.radiusM() : 120.0,
                req.strengthM() != null ? req.strengthM() : 5.0,
                req.targetElevationM(),
                req.endLon(),
                req.endLat(),
                request.getRemoteAddr()
        );
    }

    @PostMapping(value = "/maps/{id}/import/dem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public TerrainMapDto importDem(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request
    ) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("EMPTY_DEM_FILE", "Uploaded DEM file is empty");
        }
        try {
            return gisService.importDem(id, file.getOriginalFilename(), file.getBytes(), request.getRemoteAddr());
        } catch (IOException ex) {
            throw new ValidationException("FILE_READ_ERROR", "Failed to read uploaded DEM file");
        }
    }

    @PostMapping(value = "/maps/{id}/import/geojson", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public GisService.GeoJsonImportReport importGeoJsonBody(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> geojson,
            @RequestParam(required = false) SurfaceType defaultSurfaceType,
            @RequestParam(required = false) UUID defaultObjectTemplateId,
            HttpServletRequest request
    ) {
        return gisService.importGeoJson(id, geojson, defaultSurfaceType, defaultObjectTemplateId, request.getRemoteAddr());
    }

    @PostMapping(value = "/maps/{id}/import/geojson", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public GisService.GeoJsonImportReport importGeoJsonFile(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) SurfaceType defaultSurfaceType,
            @RequestParam(required = false) UUID defaultObjectTemplateId,
            HttpServletRequest request
    ) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("EMPTY_GEOJSON_FILE", "Uploaded GeoJSON file is empty");
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(file.getBytes(), MAP_TYPE);
            return gisService.importGeoJson(id, parsed, defaultSurfaceType, defaultObjectTemplateId, request.getRemoteAddr());
        } catch (IOException ex) {
            throw new ValidationException("INVALID_GEOJSON", "Failed to parse uploaded GeoJSON file: " + ex.getMessage());
        }
    }

    // ==================== Map Objects ====================

    @GetMapping("/maps/{mapId}/objects")
    public List<MapObjectDto> listMapObjects(@PathVariable UUID mapId) {
        return gisService.listMapObjects(mapId);
    }

    @PostMapping("/maps/{mapId}/objects")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public MapObjectDto createMapObject(
            @PathVariable UUID mapId,
            @Valid @RequestBody CreateMapObjectRequest req,
            HttpServletRequest request
    ) {
        return gisService.createMapObject(
                mapId,
                req.templateId(),
                req.name(),
                req.lon(),
                req.lat(),
                req.elevationM(),
                req.rotationDeg(),
                req.scale(),
                req.overrideAssetId(),
                req.overrideMaterialId(),
                req.overrideSidc(),
                req.overrideProps(),
                req.footprintGeojson(),
                request.getRemoteAddr()
        );
    }

    @PatchMapping("/maps/{mapId}/objects/{objectId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public MapObjectDto updateMapObject(
            @PathVariable UUID mapId,
            @PathVariable UUID objectId,
            @Valid @RequestBody UpdateMapObjectRequest req,
            HttpServletRequest request
    ) {
        return gisService.updateMapObject(
                mapId,
                objectId,
                req.templateId(),
                req.name(),
                req.lon(),
                req.lat(),
                req.elevationM(),
                req.rotationDeg(),
                req.scale(),
                req.overrideAssetId(),
                req.clearOverrideAssetId(),
                req.overrideMaterialId(),
                req.clearOverrideMaterialId(),
                req.overrideSidc(),
                req.clearOverrideSidc(),
                req.overrideProps(),
                req.footprintGeojson(),
                request.getRemoteAddr()
        );
    }

    @DeleteMapping("/maps/{mapId}/objects/{objectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteMapObject(
            @PathVariable UUID mapId,
            @PathVariable UUID objectId,
            HttpServletRequest request
    ) {
        gisService.deleteMapObject(mapId, objectId, request.getRemoteAddr());
    }

    // ==================== Map Surface Patches ====================

    @GetMapping("/maps/{mapId}/patches")
    public List<MapSurfacePatchDto> listPatches(@PathVariable UUID mapId) {
        return gisService.listSurfacePatches(mapId);
    }

    @PostMapping("/maps/{mapId}/patches")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public MapSurfacePatchDto createPatch(
            @PathVariable UUID mapId,
            @Valid @RequestBody CreateSurfacePatchRequest req,
            HttpServletRequest request
    ) {
        return gisService.createSurfacePatch(
                mapId,
                req.name(),
                req.surfaceType(),
                req.geojson(),
                req.props(),
                request.getRemoteAddr()
        );
    }

    @DeleteMapping("/maps/{mapId}/patches/{patchId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deletePatch(
            @PathVariable UUID mapId,
            @PathVariable UUID patchId,
            HttpServletRequest request
    ) {
        gisService.deleteSurfacePatch(mapId, patchId, request.getRemoteAddr());
    }

    // ==================== Server-Side Geomathematics ====================

    @GetMapping("/maps/{mapId}/elevation")
    public ElevationSampleDto sampleElevation(
            @PathVariable UUID mapId,
            @RequestParam double lon,
            @RequestParam double lat
    ) {
        return gisService.sampleElevation(mapId, lon, lat);
    }

    @PostMapping("/maps/{mapId}/analysis/los")
    public LosResultDto computeLos(
            @PathVariable UUID mapId,
            @Valid @RequestBody LosRequest req
    ) {
        return gisService.computeLos(
                mapId,
                req.fromLon(),
                req.fromLat(),
                req.fromHeightM() != null ? req.fromHeightM() : 2.0,
                req.toLon(),
                req.toLat(),
                req.toHeightM() != null ? req.toHeightM() : 2.0,
                req.samples() != null ? req.samples() : 0
        );
    }

    @PostMapping("/maps/{mapId}/analysis/viewshed")
    public ViewshedResultDto computeViewshed(
            @PathVariable UUID mapId,
            @Valid @RequestBody ViewshedRequest req
    ) {
        return gisService.computeViewshed(
                mapId,
                req.observerLon(),
                req.observerLat(),
                req.observerHeightM() != null ? req.observerHeightM() : 2.0,
                req.targetHeightM() != null ? req.targetHeightM() : 2.0,
                req.radiusM() != null ? req.radiusM() : 2000.0,
                req.radialRays() != null ? req.radialRays() : 72,
                req.rings() != null ? req.rings() : 20
        );
    }

    @PostMapping("/maps/{mapId}/analysis/radio-horizon")
    public RadioHorizonResultDto computeRadioHorizon(
            @PathVariable UUID mapId,
            @Valid @RequestBody RadioHorizonRequest req
    ) {
        return gisService.computeRadioHorizon(
                mapId,
                req.fromLon(),
                req.fromLat(),
                req.fromAntennaM() != null ? req.fromAntennaM() : 3.0,
                req.toLon(),
                req.toLat(),
                req.toAntennaM() != null ? req.toAntennaM() : 3.0,
                req.frequencyMhz() != null ? req.frequencyMhz() : 150.0
        );
    }

    @PostMapping("/maps/{mapId}/analysis/path")
    public PathResultDto computePath(
            @PathVariable UUID mapId,
            @Valid @RequestBody PathRequest req
    ) {
        return gisService.computePath(
                mapId,
                req.fromLon(),
                req.fromLat(),
                req.toLon(),
                req.toLat(),
                req.mobilityDomain() != null ? req.mobilityDomain() : MobilityDomain.WHEELED,
                req.maxSlopeDeg() != null ? req.maxSlopeDeg() : 0.0,
                req.vehicleWeightTons() != null ? req.vehicleWeightTons() : 15.0,
                Boolean.TRUE.equals(req.amphibious()),
                req.avoidMinefields() == null || req.avoidMinefields()
        );
    }

    // ==================== Request Records ====================

    public record ExtractMapRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 512) String description,
            @NotNull Double minLon,
            @NotNull Double minLat,
            @NotNull Double maxLon,
            @NotNull Double maxLat,
            MapScalePreset scalePreset,
            @JsonAlias("targetGridSize") Integer demGridSize,
            Boolean fetchDem,
            Boolean fetchOsm,
            List<String> basemapSourceCodes,
            Boolean offlineMode,
            Boolean synchronous
    ) {
    }

    public record UpdateMapRequest(
            @Size(max = 160) String name,
            @Size(max = 512) String description
    ) {
    }

    public record TerrainBrushRequest(
            @NotNull @JsonAlias("operation") TerrainBrushOp op,
            @NotNull Double lon,
            @NotNull Double lat,
            Double radiusM,
            Double strengthM,
            Double targetElevationM,
            Double endLon,
            Double endLat
    ) {
    }

    public record CreateMapObjectRequest(
            @NotNull UUID templateId,
            @Size(max = 160) String name,
            @NotNull Double lon,
            @NotNull Double lat,
            Double elevationM,
            Double rotationDeg,
            Double scale,
            UUID overrideAssetId,
            UUID overrideMaterialId,
            @Size(max = 20) String overrideSidc,
            Map<String, Object> overrideProps,
            Map<String, Object> footprintGeojson
    ) {
    }

    public record UpdateMapObjectRequest(
            UUID templateId,
            @Size(max = 160) String name,
            Double lon,
            Double lat,
            Double elevationM,
            Double rotationDeg,
            Double scale,
            UUID overrideAssetId,
            Boolean clearOverrideAssetId,
            UUID overrideMaterialId,
            Boolean clearOverrideMaterialId,
            @Size(max = 20) String overrideSidc,
            Boolean clearOverrideSidc,
            Map<String, Object> overrideProps,
            Map<String, Object> footprintGeojson
    ) {
    }

    public record CreateSurfacePatchRequest(
            @Size(max = 160) String name,
            @NotNull SurfaceType surfaceType,
            @NotNull Map<String, Object> geojson,
            Map<String, Object> props
    ) {
    }

    public record LosRequest(
            @NotNull Double fromLon,
            @NotNull Double fromLat,
            Double fromHeightM,
            @NotNull Double toLon,
            @NotNull Double toLat,
            Double toHeightM,
            Integer samples
    ) {
    }

    public record ViewshedRequest(
            @NotNull Double observerLon,
            @NotNull Double observerLat,
            Double observerHeightM,
            Double targetHeightM,
            Double radiusM,
            Integer radialRays,
            Integer rings
    ) {
    }

    public record RadioHorizonRequest(
            @NotNull @JsonAlias("txLon") Double fromLon,
            @NotNull @JsonAlias("txLat") Double fromLat,
            @JsonAlias("txHeightM") Double fromAntennaM,
            @NotNull @JsonAlias("rxLon") Double toLon,
            @NotNull @JsonAlias("rxLat") Double toLat,
            @JsonAlias("rxHeightM") Double toAntennaM,
            Double frequencyMhz
    ) {
    }

    public record PathRequest(
            @NotNull Double fromLon,
            @NotNull Double fromLat,
            @NotNull Double toLon,
            @NotNull Double toLat,
            @JsonAlias("domain") MobilityDomain mobilityDomain,
            Double maxSlopeDeg,
            @JsonAlias("weightTons") Double vehicleWeightTons,
            Boolean amphibious,
            Boolean avoidMinefields
    ) {
    }
}
