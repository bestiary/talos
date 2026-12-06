package ua.talos.gis.internal.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.assets.api.AssetsQueryService;
import ua.talos.catalog.api.CatalogQueryService;
import ua.talos.catalog.api.MapObjectTemplateDto;
import ua.talos.catalog.api.MobilityDomain;
import ua.talos.gis.api.BaseTileSourceDto;
import ua.talos.gis.api.ElevationSampleDto;
import ua.talos.gis.api.GisTerrainQueryService;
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
import ua.talos.gis.internal.persistence.BaseTileSourceRepository;
import ua.talos.gis.internal.persistence.MapObjectRepository;
import ua.talos.gis.internal.persistence.MapSurfacePatchRepository;
import ua.talos.gis.internal.persistence.TerrainMapRepository;
import ua.talos.shared.api.AuditLogRequestedEvent;
import ua.talos.shared.api.AuthenticatedUser;
import ua.talos.shared.api.ConflictException;
import ua.talos.shared.api.CurrentUserProvider;
import ua.talos.shared.api.ResourceNotFoundException;
import ua.talos.shared.api.ValidationException;
import ua.talos.symbology.api.SymbologyQueryService;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class GisService implements GisTerrainQueryService {

    private final BaseTileSourceRepository sourceRepo;
    private final TerrainMapRepository mapRepo;
    private final MapObjectRepository objectRepo;
    private final MapSurfacePatchRepository patchRepo;
    private final TerrainGridStore gridStore;
    private final TileProxyService tileProxyService;
    private final MapExtractionService extractionService;
    private final TerrainMathService mathService;
    private final CatalogQueryService catalogQueryService;
    private final AssetsQueryService assetsQueryService;
    private final SymbologyQueryService symbologyQueryService;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;

    public GisService(
            BaseTileSourceRepository sourceRepo,
            TerrainMapRepository mapRepo,
            MapObjectRepository objectRepo,
            MapSurfacePatchRepository patchRepo,
            TerrainGridStore gridStore,
            TileProxyService tileProxyService,
            MapExtractionService extractionService,
            TerrainMathService mathService,
            CatalogQueryService catalogQueryService,
            AssetsQueryService assetsQueryService,
            SymbologyQueryService symbologyQueryService,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher
    ) {
        this.sourceRepo = sourceRepo;
        this.mapRepo = mapRepo;
        this.objectRepo = objectRepo;
        this.patchRepo = patchRepo;
        this.gridStore = gridStore;
        this.tileProxyService = tileProxyService;
        this.extractionService = extractionService;
        this.mathService = mathService;
        this.catalogQueryService = catalogQueryService;
        this.assetsQueryService = assetsQueryService;
        this.symbologyQueryService = symbologyQueryService;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
    }

    public record GeoJsonImportReport(int objectsCreated, int patchesCreated, int skippedFeatures) {
    }

    // ==================== GisTerrainQueryService (Public Module API) ====================

    @Override
    @Transactional(readOnly = true)
    public List<TerrainMapDto> listMaps() {
        return mapRepo.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TerrainMapDto> findMapById(UUID mapId) {
        return mapRepo.findById(mapId);
    }

    @Override
    @Transactional(readOnly = true)
    public ElevationSampleDto sampleElevation(UUID mapId, double lon, double lat) {
        return mathService.sampleElevation(mapId, lon, lat);
    }

    @Override
    @Transactional(readOnly = true)
    public LosResultDto computeLos(
            UUID mapId, double fromLon, double fromLat, double fromHeightM,
            double toLon, double toLat, double toHeightM, int samples
    ) {
        return mathService.computeLos(mapId, fromLon, fromLat, fromHeightM, toLon, toLat, toHeightM, samples);
    }

    @Override
    @Transactional(readOnly = true)
    public ViewshedResultDto computeViewshed(
            UUID mapId, double observerLon, double observerLat, double observerHeightM,
            double targetHeightM, double radiusM, int radialRays, int rings
    ) {
        return mathService.computeViewshed(
                mapId, observerLon, observerLat, observerHeightM, targetHeightM, radiusM, radialRays, rings
        );
    }

    @Override
    @Transactional(readOnly = true)
    public RadioHorizonResultDto computeRadioHorizon(
            UUID mapId, double fromLon, double fromLat, double fromAntennaM,
            double toLon, double toLat, double toAntennaM, double frequencyMhz
    ) {
        return mathService.computeRadioHorizon(
                mapId, fromLon, fromLat, fromAntennaM, toLon, toLat, toAntennaM, frequencyMhz
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PathResultDto computePath(
            UUID mapId, double fromLon, double fromLat, double toLon, double toLat,
            MobilityDomain mobilityDomain, double maxSlopeDeg, double vehicleWeightTons,
            boolean amphibious, boolean avoidMinefields
    ) {
        return mathService.computePath(
                mapId, fromLon, fromLat, toLon, toLat,
                mobilityDomain, maxSlopeDeg, vehicleWeightTons, amphibious, avoidMinefields
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<MapObjectDto> listMapObjects(UUID mapId) {
        requireMap(mapId);
        return objectRepo.findByMapId(mapId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MapSurfacePatchDto> listSurfacePatches(UUID mapId) {
        requireMap(mapId);
        return patchRepo.findByMapId(mapId);
    }

    // ==================== Tile Sources ====================

    @Transactional(readOnly = true)
    public List<BaseTileSourceDto> listTileSources(TileSourceKind kind, TileSourceCategory category, boolean enabledOnly) {
        return sourceRepo.findAll().stream()
                .filter(s -> kind == null || s.kind() == kind)
                .filter(s -> category == null || s.category() == category)
                .filter(s -> !enabledOnly || s.enabled())
                .toList();
    }

    @Transactional
    public BaseTileSourceDto createTileSource(BaseTileSourceDto req, String ipAddress) {
        String code = TileProxyService.sanitizeSourceCode(req.code());
        validateTileSourceFields(req);
        if (sourceRepo.existsByCode(code)) {
            throw new ConflictException("TILE_SOURCE_CODE_EXISTS", "Tile source code already exists: " + code);
        }
        UUID id = UUID.randomUUID();
        BaseTileSourceDto toSave = new BaseTileSourceDto(
                id, code, req.name().trim(), req.kind(), req.category(),
                req.urlTemplate().trim(), req.attribution() != null ? req.attribution().trim() : "",
                GeoMath.clampInt(req.minZoom(), 0, 22),
                GeoMath.clampInt(req.maxZoom(), 0, 22),
                req.enabled(), req.defaultSource()
        );
        if (toSave.defaultSource()) {
            sourceRepo.clearDefaultForKind(toSave.kind(), id);
        }
        BaseTileSourceDto saved = sourceRepo.insert(toSave);
        audit("GIS_SOURCE_CREATED", "TILE_SOURCE", id.toString(), Map.of("code", code, "kind", saved.kind().name()), ipAddress);
        return saved;
    }

    @Transactional
    public BaseTileSourceDto updateTileSource(UUID id, BaseTileSourceDto req, String ipAddress) {
        BaseTileSourceDto existing = sourceRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TILE_SOURCE_NOT_FOUND", "Tile source not found: " + id));
        String code = req.code() != null && !req.code().isBlank()
                ? TileProxyService.sanitizeSourceCode(req.code())
                : existing.code();
        validateTileSourceFields(req);
        if (!code.equals(existing.code()) && sourceRepo.existsByCode(code)) {
            throw new ConflictException("TILE_SOURCE_CODE_EXISTS", "Tile source code already exists: " + code);
        }
        BaseTileSourceDto updated = new BaseTileSourceDto(
                id, code, req.name().trim(), req.kind(), req.category(),
                req.urlTemplate().trim(), req.attribution() != null ? req.attribution().trim() : "",
                GeoMath.clampInt(req.minZoom(), 0, 22),
                GeoMath.clampInt(req.maxZoom(), 0, 22),
                req.enabled(), req.defaultSource()
        );
        if (updated.defaultSource()) {
            sourceRepo.clearDefaultForKind(updated.kind(), id);
        }
        sourceRepo.update(updated);
        audit("GIS_SOURCE_UPDATED", "TILE_SOURCE", id.toString(), Map.of("code", code), ipAddress);
        return updated;
    }

    @Transactional
    public void deleteTileSource(UUID id, String ipAddress) {
        BaseTileSourceDto existing = sourceRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TILE_SOURCE_NOT_FOUND", "Tile source not found: " + id));
        sourceRepo.deleteById(id);
        audit("GIS_SOURCE_DELETED", "TILE_SOURCE", id.toString(), Map.of("code", existing.code()), ipAddress);
    }

    public TileProxyService.TileResponse getTile(String sourceCode, int z, int x, int y) {
        return tileProxyService.getTile(sourceCode, z, x, y);
    }

    public byte[] getMapBasemapTexture(UUID mapId, String sourceCode) {
        TerrainMapDto map = requireMap(mapId);
        String resolvedSource = (sourceCode == null || sourceCode.isBlank()) ? "esri-satellite" : sourceCode.trim();
        return tileProxyService.renderStitchedBasemapForBbox(
                map.id(), resolvedSource, map.minLon(), map.minLat(), map.maxLon(), map.maxLat()
        );
    }

    public TerrainMapDto reextractOsm(UUID mapId, String ipAddress) {
        TerrainMapDto updated = extractionService.reextractOsmForMap(mapId);
        audit("GIS_MAP_OSM_REEXTRACTED", "TERRAIN_MAP", mapId.toString(),
                Map.of("objects", updated.objectCount(), "patches", updated.patchCount()), ipAddress);
        return updated;
    }

    public TileProxyService.TileArchiveImportReport importTileArchive(String sourceCode, byte[] zipBytes, String ipAddress) {
        TileProxyService.TileArchiveImportReport report = tileProxyService.importTileArchive(sourceCode, zipBytes);
        audit("GIS_TILE_ARCHIVE_IMPORTED", "TILE_SOURCE", report.sourceCode(),
                Map.of("tilesImported", report.tilesImported(), "skippedEntries", report.skippedEntries()), ipAddress);
        return report;
    }

    // ==================== Terrain Maps ====================

    @Transactional(readOnly = true)
    public TerrainMapDto getMap(UUID id) {
        return requireMap(id);
    }

    public TerrainMapDto extractMap(
            String name,
            String description,
            double minLon,
            double minLat,
            double maxLon,
            double maxLat,
            MapScalePreset scalePreset,
            int demGridSize,
            boolean fetchDem,
            boolean fetchOsm,
            List<String> basemapSourceCodes,
            boolean offlineMode,
            boolean synchronous,
            String ipAddress
    ) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("INVALID_MAP_NAME", "Map name is required");
        }
        String actor = currentUserProvider.currentUser().map(AuthenticatedUser::username).orElse("system");
        TerrainMapDto created = extractionService.startExtraction(new MapExtractionService.ExtractionSpec(
                name, description, minLon, minLat, maxLon, maxLat,
                scalePreset, demGridSize, fetchDem, fetchOsm, basemapSourceCodes,
                offlineMode, synchronous, actor
        ));
        audit("GIS_MAP_EXTRACTION_STARTED", "TERRAIN_MAP", created.id().toString(),
                Map.of("name", created.name(), "scalePreset", created.scalePreset().name(), "offlineMode", offlineMode),
                ipAddress);
        return created;
    }

    @Transactional
    public TerrainMapDto updateMap(UUID id, String name, String description, String ipAddress) {
        TerrainMapDto existing = requireMap(id);
        String nextName = (name != null && !name.isBlank()) ? name.trim() : existing.name();
        String nextDesc = description != null ? description.trim() : existing.description();
        mapRepo.updateMetadata(id, nextName, nextDesc);
        audit("GIS_MAP_UPDATED", "TERRAIN_MAP", id.toString(), Map.of("name", nextName), ipAddress);
        return requireMap(id);
    }

    @Transactional
    public void deleteMap(UUID id, String ipAddress) {
        TerrainMapDto existing = requireMap(id);
        mapRepo.deleteById(id);
        gridStore.deleteMapStorage(id);
        audit("GIS_MAP_DELETED", "TERRAIN_MAP", id.toString(), Map.of("name", existing.name()), ipAddress);
    }

    @Transactional(readOnly = true)
    public HeightmapGridDto getHeightmap(UUID mapId, int lod) {
        TerrainMapDto map = requireMap(mapId);
        return gridStore.loadHeightmapLod(map, lod);
    }

    @Transactional
    public TerrainMapDto applyTerrainBrush(
            UUID mapId,
            TerrainBrushOp op,
            double lon,
            double lat,
            double radiusM,
            double strengthM,
            Double targetElevationM,
            Double endLon,
            Double endLat,
            String ipAddress
    ) {
        TerrainMapDto map = requireMap(mapId);
        TerrainGridStore.SavedGridResult saved = gridStore.applyBrush(
                map, op, lon, lat, radiusM, strengthM, targetElevationM, endLon, endLat
        );
        mapRepo.updateDemMetadata(
                mapId, saved.cols(), saved.rows(), saved.resolutionM(),
                saved.minElevationM(), saved.maxElevationM(), saved.lodManifest()
        );
        audit("GIS_TERRAIN_BRUSH_APPLIED", "TERRAIN_MAP", mapId.toString(),
                Map.of("op", op.name(), "radiusM", radiusM, "strengthM", strengthM), ipAddress);
        return requireMap(mapId);
    }

    @Transactional
    public TerrainMapDto importDem(UUID mapId, String filename, byte[] fileBytes, String ipAddress) {
        TerrainMapDto map = requireMap(mapId);
        TerrainGridStore.SavedGridResult saved = gridStore.importDemFile(map, filename, fileBytes);
        mapRepo.updateDemMetadata(
                mapId, saved.cols(), saved.rows(), saved.resolutionM(),
                saved.minElevationM(), saved.maxElevationM(), saved.lodManifest()
        );
        audit("GIS_DEM_IMPORTED", "TERRAIN_MAP", mapId.toString(),
                Map.of("filename", filename != null ? filename : "upload", "cols", saved.cols(), "rows", saved.rows()),
                ipAddress);
        return requireMap(mapId);
    }

    @SuppressWarnings("unchecked")
    @Transactional
    public GeoJsonImportReport importGeoJson(
            UUID mapId,
            Map<String, Object> geojsonPayload,
            SurfaceType defaultSurfaceType,
            UUID defaultObjectTemplateId,
            String ipAddress
    ) {
        TerrainMapDto map = requireMap(mapId);
        if (geojsonPayload == null || geojsonPayload.isEmpty()) {
            throw new ValidationException("INVALID_GEOJSON", "GeoJSON payload is empty");
        }
        TerrainGridStore.LoadedHeightGrid grid = gridStore.loadGrid(map);

        List<Map<String, Object>> features = new ArrayList<>();
        Object type = geojsonPayload.get("type");
        if ("FeatureCollection".equals(type) && geojsonPayload.get("features") instanceof List<?> list) {
            for (Object f : list) {
                if (f instanceof Map<?, ?> fm) {
                    features.add((Map<String, Object>) fm);
                }
            }
        } else if ("Feature".equals(type)) {
            features.add(geojsonPayload);
        } else if (GeoMath.extractGeometryMap(geojsonPayload) != null) {
            features.add(Map.of("type", "Feature", "properties", Map.of(), "geometry", geojsonPayload));
        } else {
            throw new ValidationException("INVALID_GEOJSON", "Expected GeoJSON FeatureCollection, Feature, or Geometry");
        }

        UUID fallbackTemplateId = defaultObjectTemplateId;
        if (fallbackTemplateId == null) {
            fallbackTemplateId = catalogQueryService.listMapObjectTemplates().stream()
                    .findFirst().map(MapObjectTemplateDto::id).orElse(null);
        } else {
            requireTemplate(fallbackTemplateId);
        }

        int createdObjects = 0;
        int createdPatches = 0;
        int skipped = 0;
        Instant now = Instant.now();

        for (Map<String, Object> feat : features) {
            Map<String, Object> geom = GeoMath.extractGeometryMap(feat);
            if (geom == null) {
                skipped++;
                continue;
            }
            Map<String, Object> props = feat.get("properties") instanceof Map<?, ?> pm
                    ? new LinkedHashMap<>((Map<String, Object>) pm)
                    : new LinkedHashMap<>();

            String geomType = String.valueOf(geom.get("type"));
            String featName = props.get("name") != null ? String.valueOf(props.get("name")).trim() : null;

            if ("Point".equals(geomType)) {
                UUID tplId = resolveFeatureTemplateId(props, fallbackTemplateId);
                GeoMath.ParsedGeometry parsed = GeoMath.parseGeoJsonGeometry(geom);
                if (tplId == null || parsed.points().isEmpty()) {
                    skipped++;
                    continue;
                }
                double lon = parsed.points().get(0)[0];
                double lat = parsed.points().get(0)[1];
                double elev = grid.sample(lon, lat);
                String objName = (featName != null && !featName.isBlank()) ? featName : "GeoJSON об'єкт";

                objectRepo.insert(new MapObjectDto(
                        UUID.randomUUID(), mapId, tplId, truncate(objName, 160), "GEOJSON", null,
                        lon, lat, Math.round(elev * 100.0) / 100.0,
                        0.0, 1.0, null, null, null,
                        props, null, now, now
                ));
                createdObjects++;
            } else {
                SurfaceType st = resolveFeatureSurfaceType(props, defaultSurfaceType);
                String patchName = (featName != null && !featName.isBlank()) ? featName : st.name() + " (GeoJSON)";
                patchRepo.insert(new MapSurfacePatchDto(
                        UUID.randomUUID(), mapId, truncate(patchName, 160), st, geom, props, now, now
                ));
                createdPatches++;
            }
        }

        audit("GIS_GEOJSON_IMPORTED", "TERRAIN_MAP", mapId.toString(),
                Map.of("objectsCreated", createdObjects, "patchesCreated", createdPatches, "skipped", skipped),
                ipAddress);
        return new GeoJsonImportReport(createdObjects, createdPatches, skipped);
    }

    // ==================== Map Objects CRUD ====================

    @Transactional
    public MapObjectDto createMapObject(
            UUID mapId,
            UUID templateId,
            String name,
            double lon,
            double lat,
            Double elevationM,
            Double rotationDeg,
            Double scale,
            UUID overrideAssetId,
            UUID overrideMaterialId,
            String overrideSidc,
            Map<String, Object> overrideProps,
            Map<String, Object> footprintGeojson,
            String ipAddress
    ) {
        TerrainMapDto map = requireMap(mapId);
        MapObjectTemplateDto tpl = requireTemplate(templateId);
        validateOverrides(overrideAssetId, overrideMaterialId, overrideSidc);

        double elev = elevationM != null
                ? elevationM
                : gridStore.loadGrid(map).sample(lon, lat);
        String objName = (name != null && !name.isBlank()) ? name.trim() : tpl.name();
        Instant now = Instant.now();

        MapObjectDto saved = objectRepo.insert(new MapObjectDto(
                UUID.randomUUID(),
                mapId,
                templateId,
                truncate(objName, 160),
                "MANUAL",
                null,
                lon, lat,
                Math.round(elev * 100.0) / 100.0,
                rotationDeg != null ? rotationDeg : 0.0,
                (scale != null && scale > 0.0) ? scale : 1.0,
                overrideAssetId,
                overrideMaterialId,
                normalizeSidc(overrideSidc),
                overrideProps != null ? overrideProps : Map.of(),
                footprintGeojson,
                now, now
        ));
        audit("GIS_MAP_OBJECT_CREATED", "MAP_OBJECT", saved.id().toString(),
                Map.of("mapId", mapId.toString(), "name", saved.name(), "templateId", templateId.toString()), ipAddress);
        return saved;
    }

    @Transactional
    public MapObjectDto updateMapObject(
            UUID mapId,
            UUID objectId,
            UUID templateId,
            String name,
            Double lon,
            Double lat,
            Double elevationM,
            Double rotationDeg,
            Double scale,
            UUID overrideAssetId,
            Boolean clearOverrideAssetId,
            UUID overrideMaterialId,
            Boolean clearOverrideMaterialId,
            String overrideSidc,
            Boolean clearOverrideSidc,
            Map<String, Object> overrideProps,
            Map<String, Object> footprintGeojson,
            String ipAddress
    ) {
        TerrainMapDto map = requireMap(mapId);
        MapObjectDto existing = objectRepo.findByIdAndMapId(objectId, mapId)
                .orElseThrow(() -> new ResourceNotFoundException("MAP_OBJECT_NOT_FOUND", "Map object not found: " + objectId));

        UUID nextTemplateId = templateId != null ? templateId : existing.templateId();
        if (templateId != null) {
            requireTemplate(templateId);
        }

        UUID nextAssetId = Boolean.TRUE.equals(clearOverrideAssetId)
                ? null
                : (overrideAssetId != null ? overrideAssetId : existing.overrideAssetId());
        UUID nextMaterialId = Boolean.TRUE.equals(clearOverrideMaterialId)
                ? null
                : (overrideMaterialId != null ? overrideMaterialId : existing.overrideMaterialId());
        String nextSidc = Boolean.TRUE.equals(clearOverrideSidc)
                ? null
                : (overrideSidc != null ? normalizeSidc(overrideSidc) : existing.overrideSidc());

        validateOverrides(nextAssetId, nextMaterialId, nextSidc);

        double nextLon = lon != null ? lon : existing.lon();
        double nextLat = lat != null ? lat : existing.lat();
        double nextElev;
        if (elevationM != null) {
            nextElev = elevationM;
        } else if (lon != null || lat != null) {
            nextElev = gridStore.loadGrid(map).sample(nextLon, nextLat);
        } else {
            nextElev = existing.elevationM();
        }

        MapObjectDto updated = new MapObjectDto(
                existing.id(),
                mapId,
                nextTemplateId,
                (name != null && !name.isBlank()) ? truncate(name.trim(), 160) : existing.name(),
                existing.source(),
                existing.osmId(),
                nextLon,
                nextLat,
                Math.round(nextElev * 100.0) / 100.0,
                rotationDeg != null ? rotationDeg : existing.rotationDeg(),
                (scale != null && scale > 0.0) ? scale : existing.scale(),
                nextAssetId,
                nextMaterialId,
                nextSidc,
                overrideProps != null ? overrideProps : existing.overrideProps(),
                footprintGeojson != null ? footprintGeojson : existing.footprintGeojson(),
                existing.createdAt(),
                Instant.now()
        );
        objectRepo.update(updated);
        audit("GIS_MAP_OBJECT_UPDATED", "MAP_OBJECT", objectId.toString(),
                Map.of("mapId", mapId.toString(), "name", updated.name()), ipAddress);
        return updated;
    }

    @Transactional
    public void deleteMapObject(UUID mapId, UUID objectId, String ipAddress) {
        requireMap(mapId);
        int deleted = objectRepo.deleteByIdAndMapId(objectId, mapId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("MAP_OBJECT_NOT_FOUND", "Map object not found: " + objectId);
        }
        audit("GIS_MAP_OBJECT_DELETED", "MAP_OBJECT", objectId.toString(), Map.of("mapId", mapId.toString()), ipAddress);
    }

    // ==================== Surface Patches CRUD ====================

    @Transactional
    public MapSurfacePatchDto createSurfacePatch(
            UUID mapId,
            String name,
            SurfaceType surfaceType,
            Map<String, Object> geojson,
            Map<String, Object> props,
            String ipAddress
    ) {
        requireMap(mapId);
        if (surfaceType == null) {
            throw new ValidationException("INVALID_SURFACE_TYPE", "Surface type is required");
        }
        if (GeoMath.extractGeometryMap(geojson) == null) {
            throw new ValidationException("INVALID_GEOJSON", "Surface patch requires a valid GeoJSON Geometry or Feature");
        }
        String patchName = (name != null && !name.isBlank()) ? truncate(name.trim(), 160) : surfaceType.name();
        Instant now = Instant.now();
        MapSurfacePatchDto saved = patchRepo.insert(new MapSurfacePatchDto(
                UUID.randomUUID(), mapId, patchName, surfaceType, geojson,
                props != null ? props : Map.of(), now, now
        ));
        audit("GIS_SURFACE_PATCH_CREATED", "SURFACE_PATCH", saved.id().toString(),
                Map.of("mapId", mapId.toString(), "surfaceType", surfaceType.name()), ipAddress);
        return saved;
    }

    @Transactional
    public void deleteSurfacePatch(UUID mapId, UUID patchId, String ipAddress) {
        requireMap(mapId);
        int deleted = patchRepo.deleteByIdAndMapId(patchId, mapId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("SURFACE_PATCH_NOT_FOUND", "Surface patch not found: " + patchId);
        }
        audit("GIS_SURFACE_PATCH_DELETED", "SURFACE_PATCH", patchId.toString(), Map.of("mapId", mapId.toString()), ipAddress);
    }

    // ==================== Validation & Helpers ====================

    private TerrainMapDto requireMap(UUID mapId) {
        return mapRepo.findById(mapId)
                .orElseThrow(() -> new ResourceNotFoundException("MAP_NOT_FOUND", "Terrain map not found: " + mapId));
    }

    private MapObjectTemplateDto requireTemplate(UUID templateId) {
        if (templateId == null) {
            throw new ValidationException("TEMPLATE_REQUIRED", "Map object templateId is required");
        }
        return catalogQueryService.findMapObjectTemplateById(templateId)
                .orElseThrow(() -> new ResourceNotFoundException("MAP_OBJECT_TEMPLATE_NOT_FOUND",
                        "Map object template not found: " + templateId));
    }

    private void validateOverrides(UUID overrideAssetId, UUID overrideMaterialId, String overrideSidc) {
        if (overrideSidc != null && !overrideSidc.isBlank()) {
            symbologyQueryService.validateSidc(overrideSidc.trim());
        }
        if (overrideAssetId != null && assetsQueryService.findModelById(overrideAssetId).isEmpty()) {
            throw new ResourceNotFoundException("MODEL_NOT_FOUND", "3D model asset not found: " + overrideAssetId);
        }
        if (overrideMaterialId != null && assetsQueryService.findMaterialPresetById(overrideMaterialId).isEmpty()) {
            throw new ResourceNotFoundException("MATERIAL_PRESET_NOT_FOUND", "Material preset not found: " + overrideMaterialId);
        }
    }

    private void validateTileSourceFields(BaseTileSourceDto req) {
        if (req.name() == null || req.name().isBlank()) {
            throw new ValidationException("INVALID_TILE_SOURCE", "Tile source name is required");
        }
        if (req.kind() == null || req.category() == null) {
            throw new ValidationException("INVALID_TILE_SOURCE", "Tile source kind and category are required");
        }
        if (req.urlTemplate() == null || req.urlTemplate().isBlank()
                || (!req.urlTemplate().startsWith("http://") && !req.urlTemplate().startsWith("https://"))) {
            throw new ValidationException("INVALID_TILE_SOURCE_URL", "urlTemplate must start with http:// or https://");
        }
        if (req.minZoom() > req.maxZoom()) {
            throw new ValidationException("INVALID_ZOOM_RANGE", "minZoom cannot exceed maxZoom");
        }
    }

    private UUID resolveFeatureTemplateId(Map<String, Object> props, UUID fallback) {
        Object raw = props.get("templateId");
        if (raw instanceof String s && !s.isBlank()) {
            try {
                UUID id = UUID.fromString(s.trim());
                if (catalogQueryService.findMapObjectTemplateById(id).isPresent()) {
                    return id;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return fallback;
    }

    private SurfaceType resolveFeatureSurfaceType(Map<String, Object> props, SurfaceType fallback) {
        Object raw = props.get("surfaceType");
        if (raw instanceof String s && !s.isBlank()) {
            try {
                return SurfaceType.valueOf(s.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return fallback != null ? fallback : SurfaceType.SOIL;
    }

    private static String normalizeSidc(String sidc) {
        return (sidc == null || sidc.isBlank()) ? null : sidc.trim();
    }

    private static String truncate(String s, int maxLen) {
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }

    private void audit(String action, String targetType, String targetId, Map<String, Object> details, String ipAddress) {
        eventPublisher.publishEvent(AuditLogRequestedEvent.now(action, targetType, targetId, details, ipAddress));
    }
}
