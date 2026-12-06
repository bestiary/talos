package ua.talos.gis.internal.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ua.talos.catalog.api.CatalogQueryService;
import ua.talos.catalog.api.MapObjectCategory;
import ua.talos.catalog.api.MapObjectTemplateDto;
import ua.talos.gis.api.BaseTileSourceDto;
import ua.talos.gis.api.MapObjectDto;
import ua.talos.gis.api.MapScalePreset;
import ua.talos.gis.api.MapStatus;
import ua.talos.gis.api.MapSurfacePatchDto;
import ua.talos.gis.api.SurfaceType;
import ua.talos.gis.api.TerrainMapDto;
import ua.talos.gis.api.TileSourceKind;
import ua.talos.gis.internal.persistence.BaseTileSourceRepository;
import ua.talos.gis.internal.persistence.MapObjectRepository;
import ua.talos.gis.internal.persistence.MapSurfacePatchRepository;
import ua.talos.gis.internal.persistence.TerrainMapRepository;
import ua.talos.shared.api.StorageProperties;
import ua.talos.shared.api.ValidationException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Extracts arbitrary real-world geographic areas (500 m to 400 km) into local PostGIS + binary heightmaps:
 * AWS Terrarium RGB-DEM (with deterministic synthetic fallback when offline),
 * OSM Overpass API vector extraction mapped to catalog MapObjectTemplates & surface patches,
 * and local basemap tile pre-caching.
 */
@Service
public class MapExtractionService {

    private static final Logger log = LoggerFactory.getLogger(MapExtractionService.class);

    private final TerrainMapRepository mapRepo;
    private final MapObjectRepository objectRepo;
    private final MapSurfacePatchRepository patchRepo;
    private final BaseTileSourceRepository sourceRepo;
    private final TerrainGridStore gridStore;
    private final TileProxyService tileProxyService;
    private final CatalogQueryService catalogQueryService;
    private final StorageProperties storageProperties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final ExecutorService virtualExecutor;

    public MapExtractionService(
            TerrainMapRepository mapRepo,
            MapObjectRepository objectRepo,
            MapSurfacePatchRepository patchRepo,
            BaseTileSourceRepository sourceRepo,
            TerrainGridStore gridStore,
            TileProxyService tileProxyService,
            CatalogQueryService catalogQueryService,
            StorageProperties storageProperties,
            ObjectMapper objectMapper
    ) {
        this.mapRepo = mapRepo;
        this.objectRepo = objectRepo;
        this.patchRepo = patchRepo;
        this.sourceRepo = sourceRepo;
        this.gridStore = gridStore;
        this.tileProxyService = tileProxyService;
        this.catalogQueryService = catalogQueryService;
        this.storageProperties = storageProperties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.virtualExecutor = Executors.newVirtualThreadPerTaskExecutor();
    }

    @PreDestroy
    void shutdown() {
        virtualExecutor.shutdownNow();
    }

    public record ExtractionSpec(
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
            String createdBy
    ) {
    }

    public TerrainMapDto startExtraction(ExtractionSpec spec) {
        validateBbox(spec.minLon(), spec.minLat(), spec.maxLon(), spec.maxLat());

        double centerLon = 0.5 * (spec.minLon() + spec.maxLon());
        double centerLat = 0.5 * (spec.minLat() + spec.maxLat());
        double widthM = GeoMath.haversineDistanceM(spec.minLon(), centerLat, spec.maxLon(), centerLat);
        double heightM = GeoMath.haversineDistanceM(centerLon, spec.minLat(), centerLon, spec.maxLat());

        if (widthM < 200.0 || heightM < 200.0) {
            throw new ValidationException("BBOX_TOO_SMALL", "Map bounding box must be at least 200m x 200m");
        }
        if (widthM > 500_000.0 || heightM > 500_000.0) {
            throw new ValidationException("BBOX_TOO_LARGE", "Map bounding box must not exceed 500km x 500km");
        }

        int gridSize = GeoMath.clampInt(spec.demGridSize() <= 0 ? 129 : spec.demGridSize(), 33, 257);
        int utmSrid = GeoMath.computeUtmSrid(centerLon, centerLat);
        MapScalePreset preset = spec.scalePreset() != null
                ? spec.scalePreset()
                : GeoMath.inferScalePreset(widthM, heightM);

        UUID mapId = UUID.randomUUID();
        Instant now = Instant.now();

        // Write initial synthetic heightmap immediately so map is always structurally valid even while extracting
        float[] initialDem = TerrainGridStore.generateSyntheticTerrain(
                gridSize, gridSize, spec.minLon(), spec.minLat(), spec.maxLon(), spec.maxLat()
        );
        TerrainGridStore.SavedGridResult initSaved = gridStore.saveGrid(
                mapId, gridSize, gridSize,
                spec.minLon(), spec.minLat(), spec.maxLon(), spec.maxLat(),
                widthM, heightM, initialDem, "INITIALIZING"
        );

        mapRepo.insert(
                mapId,
                spec.name().trim(),
                spec.description() != null ? spec.description().trim() : null,
                preset,
                spec.minLon(), spec.minLat(), spec.maxLon(), spec.maxLat(),
                centerLon, centerLat, utmSrid,
                Math.round(widthM * 10.0) / 10.0,
                Math.round(heightM * 10.0) / 10.0,
                initSaved.cols(), initSaved.rows(), initSaved.resolutionM(),
                initSaved.minElevationM(), initSaved.maxElevationM(),
                initSaved.lodManifest(),
                initSaved.storagePath(),
                MapStatus.EXTRACTING,
                10,
                "Ініціалізація витягування карти...",
                spec.createdBy() != null ? spec.createdBy() : "system",
                now
        );

        if (spec.synchronous()) {
            executeExtraction(mapId, spec, widthM, heightM, gridSize);
        } else {
            virtualExecutor.submit(() -> executeExtraction(mapId, spec, widthM, heightM, gridSize));
        }

        return mapRepo.findById(mapId).orElseThrow();
    }

    private void executeExtraction(UUID mapId, ExtractionSpec spec, double widthM, double heightM, int gridSize) {
        try {
            List<String> notes = new ArrayList<>();

            // Stage 1: DEM (AWS Terrarium RGB-DEM or offline synthetic fallback)
            mapRepo.updateProgress(mapId, MapStatus.EXTRACTING, 25, "Завантаження та декодування висот (DEM)...");
            float[] demElevations = null;
            String demSource = "SYNTHETIC_FALLBACK";

            if (spec.fetchDem() && !spec.offlineMode()) {
                Optional<float[]> terrariumDem = fetchTerrariumDem(
                        spec.minLon(), spec.minLat(), spec.maxLon(), spec.maxLat(), gridSize, gridSize
                );
                if (terrariumDem.isPresent()) {
                    demElevations = terrariumDem.get();
                    demSource = "AWS_TERRARIUM_DEM";
                    notes.add("DEM: AWS Terrarium");
                } else {
                    notes.add("DEM: синтетичний рельєф (офлайн)");
                }
            } else {
                notes.add("DEM: локальний синтетичний рельєф");
            }

            if (demElevations == null) {
                demElevations = TerrainGridStore.generateSyntheticTerrain(
                        gridSize, gridSize, spec.minLon(), spec.minLat(), spec.maxLon(), spec.maxLat()
                );
            }

            TerrainGridStore.SavedGridResult savedDem = gridStore.saveGrid(
                    mapId, gridSize, gridSize,
                    spec.minLon(), spec.minLat(), spec.maxLon(), spec.maxLat(),
                    widthM, heightM, demElevations, demSource
            );
            mapRepo.updateDemMetadata(
                    mapId, savedDem.cols(), savedDem.rows(), savedDem.resolutionM(),
                    savedDem.minElevationM(), savedDem.maxElevationM(), savedDem.lodManifest()
            );

            // Stage 2: OSM Overpass API vector extraction
            int osmObjects = 0;
            int osmPatches = 0;
            if (spec.fetchOsm() && !spec.offlineMode()) {
                mapRepo.updateProgress(mapId, MapStatus.EXTRACTING, 55, "Імпорт будівель, доріг і покриттів (OSM Overpass)...");
                OsmImportCounts counts = fetchAndImportOsm(
                        mapId, spec.minLon(), spec.minLat(), spec.maxLon(), spec.maxLat(), Math.max(widthM, heightM), false
                );
                osmObjects = counts.objects();
                osmPatches = counts.patches();
                notes.add(counts.online()
                        ? "OSM: " + osmObjects + " об'єктів, " + osmPatches + " покриттів"
                        : "OSM: пропущено (" + counts.detail() + ")");
            }

            // Stage 3: Basemap tile pre-caching into local storage/gis-cache
            int cachedTiles = 0;
            if (!spec.offlineMode() && spec.basemapSourceCodes() != null && !spec.basemapSourceCodes().isEmpty()) {
                mapRepo.updateProgress(mapId, MapStatus.EXTRACTING, 80, "Кешування тайлів підкладок для роботи по LAN...");
                for (String code : spec.basemapSourceCodes()) {
                    if (code == null || code.isBlank()) continue;
                    try {
                        cachedTiles += tileProxyService.prefetchTilesForBbox(
                                code.trim(), spec.minLon(), spec.minLat(), spec.maxLon(), spec.maxLat(), 96
                        );
                    } catch (Exception ex) {
                        log.debug("Basemap prefetch skipped for '{}': {}", code, ex.getMessage());
                    }
                }
                notes.add("Кеш тайлів: " + cachedTiles);
            }

            String summary = "Готово (" + String.join("; ", notes) + ")";
            mapRepo.updateProgress(mapId, MapStatus.READY, 100, summary);
            log.info("Terrain map '{}' ({}) extracted: {}", spec.name(), mapId, summary);
        } catch (Exception ex) {
            log.warn("Terrain map extraction failed for {}: {}", mapId, ex.getMessage(), ex);
            mapRepo.updateProgress(mapId, MapStatus.FAILED, 100, "Помилка витягування: " + ex.getMessage());
        }
    }

    /**
     * Fetches & caches AWS Terrarium RGB-DEM PNG tiles covering the BBox and bilinearly resamples
     * onto a (cols x rows) elevation grid. Returns empty if tiles cannot be downloaded (offline).
     */
    private Optional<float[]> fetchTerrariumDem(
            double minLon, double minLat, double maxLon, double maxLat, int cols, int rows
    ) {
        Optional<BaseTileSourceDto> demSourceOpt = sourceRepo.findDefaultByKind(TileSourceKind.DEM_TERRARIUM);
        if (demSourceOpt.isEmpty()) {
            return Optional.empty();
        }
        BaseTileSourceDto demSource = demSourceOpt.get();

        // Pick highest zoom <= 14 where tile grid <= 25 tiles
        int zoom = Math.max(demSource.minZoom(), 6);
        int maxZ = Math.min(demSource.maxZoom(), 14);
        for (int z = zoom; z <= maxZ; z++) {
            int x0 = GeoMath.lonToTileX(minLon, z);
            int x1 = GeoMath.lonToTileX(maxLon, z);
            int y0 = GeoMath.latToTileY(maxLat, z);
            int y1 = GeoMath.latToTileY(minLat, z);
            long tileCount = (long) (x1 - x0 + 1) * (y1 - y0 + 1);
            if (tileCount <= 25) {
                zoom = z;
            } else {
                break;
            }
        }

        int txMin = GeoMath.lonToTileX(minLon, zoom);
        int txMax = GeoMath.lonToTileX(maxLon, zoom);
        int tyMin = GeoMath.latToTileY(maxLat, zoom);
        int tyMax = GeoMath.latToTileY(minLat, zoom);

        Map<Long, BufferedImage> tileImages = new HashMap<>();
        for (int tx = txMin; tx <= txMax; tx++) {
            for (int ty = tyMin; ty <= tyMax; ty++) {
                Optional<BufferedImage> img = loadOrFetchDemTile(demSource, zoom, tx, ty);
                if (img.isEmpty()) {
                    return Optional.empty();
                }
                tileImages.put((((long) tx) << 32) | (ty & 0xFFFFFFFFL), img.get());
            }
        }

        float[] result = new float[cols * rows];
        for (int r = 0; r < rows; r++) {
            double lat = maxLat - (r / (double) Math.max(1, rows - 1)) * (maxLat - minLat);
            double tileYd = GeoMath.latToTileYDouble(lat, zoom);
            int ty = GeoMath.clampInt((int) Math.floor(tileYd), tyMin, tyMax);
            double py = GeoMath.clamp((tileYd - ty) * 255.0, 0.0, 255.0);

            for (int c = 0; c < cols; c++) {
                double lon = minLon + (c / (double) Math.max(1, cols - 1)) * (maxLon - minLon);
                double tileXd = GeoMath.lonToTileXDouble(lon, zoom);
                int tx = GeoMath.clampInt((int) Math.floor(tileXd), txMin, txMax);
                double px = GeoMath.clamp((tileXd - tx) * 255.0, 0.0, 255.0);

                BufferedImage img = tileImages.get((((long) tx) << 32) | (ty & 0xFFFFFFFFL));
                result[r * cols + c] = (float) sampleTerrariumBilinear(img, px, py);
            }
        }
        return Optional.of(result);
    }

    private static double sampleTerrariumBilinear(BufferedImage img, double px, double py) {
        int w = img.getWidth();
        int h = img.getHeight();
        int x0 = GeoMath.clampInt((int) Math.floor(px), 0, w - 1);
        int y0 = GeoMath.clampInt((int) Math.floor(py), 0, h - 1);
        int x1 = Math.min(x0 + 1, w - 1);
        int y1 = Math.min(y0 + 1, h - 1);
        double fx = px - x0;
        double fy = py - y0;

        double h00 = GeoMath.decodeTerrariumArgb(img.getRGB(x0, y0));
        double h10 = GeoMath.decodeTerrariumArgb(img.getRGB(x1, y0));
        double h01 = GeoMath.decodeTerrariumArgb(img.getRGB(x0, y1));
        double h11 = GeoMath.decodeTerrariumArgb(img.getRGB(x1, y1));
        double top = h00 + (h10 - h00) * fx;
        double bot = h01 + (h11 - h01) * fx;
        return top + (bot - top) * fy;
    }

    private Optional<BufferedImage> loadOrFetchDemTile(BaseTileSourceDto source, int z, int x, int y) {
        Path cacheFile = storageProperties.gisCacheDir()
                .resolve("dem/terrarium")
                .resolve(String.valueOf(z))
                .resolve(String.valueOf(x))
                .resolve(y + ".png");
        try {
            if (Files.isRegularFile(cacheFile)) {
                BufferedImage cached = ImageIO.read(cacheFile.toFile());
                if (cached != null) return Optional.of(cached);
            }

            String url = source.urlTemplate()
                    .replace("{z}", String.valueOf(z))
                    .replace("{x}", String.valueOf(x))
                    .replace("{y}", String.valueOf(y));
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "TALOS-GIS/0.4")
                    .GET()
                    .build();
            HttpResponse<byte[]> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() != 200 || resp.body() == null || resp.body().length < 16) {
                return Optional.empty();
            }
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(resp.body()));
            if (img == null) {
                return Optional.empty();
            }
            Files.createDirectories(cacheFile.getParent());
            Path tmp = cacheFile.resolveSibling(cacheFile.getFileName() + ".tmp." + System.nanoTime());
            Files.write(tmp, resp.body());
            try {
                Files.move(tmp, cacheFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException ex) {
                Files.move(tmp, cacheFile, StandardCopyOption.REPLACE_EXISTING);
            }
            return Optional.of(img);
        } catch (Exception ex) {
            log.debug("Terrarium DEM tile fetch failed ({}/{}/{}): {}", z, x, y, ex.getMessage());
            return Optional.empty();
        }
    }

    private static final List<String> FALLBACK_OVERPASS_MIRRORS = List.of(
            "https://overpass.openstreetmap.fr/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://lz4.overpass-api.de/api/interpreter"
    );

    private static final int MAX_OSM_OBJECTS = 6000;
    private static final int MAX_OSM_PATCHES = 5000;

    private record OsmImportCounts(boolean online, int objects, int patches, String detail) {
    }

    public TerrainMapDto reextractOsmForMap(UUID mapId) {
        TerrainMapDto map = mapRepo.findById(mapId)
                .orElseThrow(() -> new ua.talos.shared.api.ResourceNotFoundException("MAP_NOT_FOUND", "Terrain map not found: " + mapId));
        // Existing OSM data is replaced ONLY after a fresh (or locally cached) response is available,
        // so a failed network request never wipes objects that are already on the map.
        OsmImportCounts counts = fetchAndImportOsm(
                mapId, map.minLon(), map.minLat(), map.maxLon(), map.maxLat(), Math.max(map.widthM(), map.heightM()), true
        );
        String msg;
        if (!counts.online()) {
            msg = "OSM недоступний (" + counts.detail() + "), наявні об'єкти збережено";
        } else if ("cache".equals(counts.detail())) {
            msg = "OSM недоступний, відновлено з локального кешу: " + counts.objects() + " об'єктів, " + counts.patches() + " покриттів";
        } else {
            msg = "OSM оновлено: " + counts.objects() + " об'єктів, " + counts.patches() + " покриттів";
        }
        mapRepo.updateProgress(mapId, MapStatus.READY, 100, msg);
        log.info("OSM re-extraction for map '{}' ({}): {}", map.name(), mapId, msg);
        return mapRepo.findById(mapId).orElseThrow();
    }

    private OsmImportCounts fetchAndImportOsm(
            UUID mapId, double minLon, double minLat, double maxLon, double maxLat, double maxSideM,
            boolean replaceExisting
    ) {
        List<String> candidateEndpoints = new ArrayList<>();
        sourceRepo.findDefaultByKind(TileSourceKind.OVERPASS_API)
                .map(BaseTileSourceDto::urlTemplate)
                .filter(u -> u != null && !u.isBlank())
                .ifPresent(candidateEndpoints::add);
        for (String mirror : FALLBACK_OVERPASS_MIRRORS) {
            if (!candidateEndpoints.contains(mirror)) {
                candidateEndpoints.add(mirror);
            }
        }
        if (candidateEndpoints.isEmpty()) {
            return new OsmImportCounts(false, 0, 0, "джерело не налаштовано");
        }

        String bbox = String.format(Locale.US, "%.6f,%.6f,%.6f,%.6f", minLat, minLon, maxLat, maxLon);
        String ql;
        if (maxSideM > 35_000.0) {
            // Operational scale (>35km): priority sections so water/forests/roads/rail are never truncated by buildings
            ql = """
                    [out:json][timeout:45];
                    (
                      relation["natural"="water"](%s);
                      relation["waterway"="riverbank"](%s);
                    );
                    out geom;
                    (
                      way["natural"="water"](%s);
                      way["waterway"~"^(river|canal|riverbank|dam)$"](%s);
                      way["bridge"]["bridge"!="no"]["highway"~"^(motorway|trunk|primary|secondary|tertiary)$"](%s);
                      way["bridge"]["bridge"!="no"]["railway"](%s);
                      way["railway"~"^(rail|narrow_gauge|light_rail)$"](%s);
                      way["highway"~"^(motorway|trunk|primary|secondary|tertiary|motorway_link|trunk_link|primary_link|secondary_link)$"](%s);
                      way["power"="line"](%s);
                      node["barrier"~"^(border_control|checkpoint)$"](%s);
                    );
                    out geom qt 2500;
                    (
                      way["landuse"~"^(forest|residential|industrial|military|quarry)$"](%s);
                      relation["landuse"~"^(forest|residential|industrial)$"](%s);
                      way["natural"~"^(wood|wetland)$"](%s);
                      relation["natural"~"^(wood|wetland)$"](%s);
                    );
                    out geom qt 1500;
                    """.formatted(
                    bbox, bbox,
                    bbox, bbox, bbox, bbox, bbox, bbox, bbox, bbox,
                    bbox, bbox, bbox, bbox
            );
        } else {
            // Micro-tactical & Tactical (up to 35x35km): 4 prioritized sections so buildings NEVER truncate water, forests, roads, rail or bridges
            ql = """
                    [out:json][timeout:60];
                    (
                      relation["natural"="water"](%s);
                      relation["waterway"="riverbank"](%s);
                    );
                    out geom;
                    (
                      way["natural"="water"](%s);
                      way["waterway"~"^(river|canal|stream|drain|ditch|riverbank|dam|weir)$"](%s);
                      way["bridge"]["bridge"!="no"](%s);
                      way["railway"~"^(rail|narrow_gauge|light_rail|tram|disused|abandoned)$"](%s);
                      way["highway"~"^(motorway|trunk|primary|secondary|tertiary|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link|unclassified|residential|living_street|service|track|path|footway|bridleway)$"](%s);
                      way["power"~"^(line|minor_line|substation)$"](%s);
                      node["power"="tower"](%s);
                      node["man_made"~"^(tower|mast|communications_tower|water_tower)$"](%s);
                      node["barrier"~"^(border_control|checkpoint|gate)$"](%s);
                      way["barrier"~"^(fence|wall|hedge|retaining_wall)$"](%s);
                      way["military"~"^(trench|bunker|pillbox)$"](%s);
                    );
                    out geom qt 4200;
                    (
                      way["landuse"~"^(forest|orchard|vineyard|farmland|meadow|grass|farmyard|residential|industrial|commercial|retail|cemetery|quarry|military)$"](%s);
                      relation["landuse"~"^(forest|orchard|vineyard|farmland|meadow|farmyard|residential|industrial|cemetery|quarry)$"](%s);
                      way["natural"~"^(wood|tree_row|scrub|heath|grassland|wetland|beach|sand|shingle|cliff|bare_rock|scree)$"](%s);
                      relation["natural"~"^(wood|scrub|grassland|wetland|beach)$"](%s);
                      way["leisure"~"^(park|garden|pitch|marina)$"](%s);
                      way["landuse"="allotments"](%s);
                    );
                    out geom qt 3200;
                    (
                      way["building"](%s);
                    );
                    out geom qt 6000;
                    """.formatted(
                    bbox, bbox,
                    bbox, bbox, bbox, bbox, bbox, bbox, bbox, bbox, bbox, bbox, bbox,
                    bbox, bbox, bbox, bbox, bbox, bbox,
                    bbox
            );
        }

        String form = "data=" + URLEncoder.encode(ql, StandardCharsets.UTF_8);
        String responseBody = null;
        String lastFailure = "timeout";

        for (String endpoint : candidateEndpoints) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(endpoint))
                        .timeout(Duration.ofSeconds(65))
                        .header("User-Agent", "TALOS-GIS/0.4 (Local Tactical Training Platform)")
                        .header("Accept", "application/json")
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                String body = resp.body();
                if (resp.statusCode() == 200 && body != null && body.trim().startsWith("{")) {
                    responseBody = body;
                    log.info("OSM Overpass fetched {} KB for map {} from {}", body.length() / 1024, mapId, endpoint);
                    break;
                }
                lastFailure = "HTTP " + resp.statusCode() + " від " + URI.create(endpoint).getHost();
                log.warn("OSM Overpass mirror {} returned status {} for map {}", endpoint, resp.statusCode(), mapId);
            } catch (Exception ex) {
                lastFailure = ex.getClass().getSimpleName() + " від " + endpoint;
                log.warn("OSM Overpass mirror {} failed for map {}: {}", endpoint, mapId, ex.getMessage());
            }
        }

        Path osmCacheFile = storageProperties.gisCacheDir().resolve("osm").resolve(mapId + ".json");
        boolean fromCache = false;
        if (responseBody == null) {
            // All mirrors failed: fall back to the last successful local response (offline-first rule).
            try {
                if (replaceExisting && Files.isRegularFile(osmCacheFile)) {
                    String cached = Files.readString(osmCacheFile, StandardCharsets.UTF_8);
                    if (cached.trim().startsWith("{")) {
                        responseBody = cached;
                        fromCache = true;
                        log.warn("OSM Overpass unavailable for map {} ({}), restoring from local cache", mapId, lastFailure);
                    }
                }
            } catch (Exception ex) {
                log.warn("OSM local cache unreadable for map {}: {}", mapId, ex.getMessage());
            }
        }
        if (responseBody == null) {
            return new OsmImportCounts(false, 0, 0, lastFailure);
        }

        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode elements = root.path("elements");
            if (!elements.isArray()) {
                return new OsmImportCounts(false, 0, 0, "некоректна відповідь Overpass");
            }
            if (!fromCache) {
                // Cache raw Overpass response locally (only validated responses)
                Files.createDirectories(osmCacheFile.getParent());
                Files.writeString(osmCacheFile, responseBody, StandardCharsets.UTF_8);
            }
            if (replaceExisting) {
                objectRepo.deleteByMapIdAndSource(mapId, "OSM");
                patchRepo.deleteOsmPatchesByMapId(mapId);
            }

            List<MapObjectTemplateDto> templates = catalogQueryService.listMapObjectTemplates();
            TerrainMapDto map = mapRepo.findById(mapId).orElseThrow();
            TerrainGridStore.LoadedHeightGrid grid = gridStore.loadGrid(map);

            int objCount = 0;
            int patchCount = 0;
            Instant now = Instant.now();
            java.util.Set<String> seenPatchKeys = new java.util.HashSet<>();
            java.util.Set<String> seenObjKeys = new java.util.HashSet<>();

            for (JsonNode elem : elements) {
                JsonNode tags = elem.path("tags");
                if (!tags.isObject() || tags.isEmpty()) continue;

                long osmId = elem.path("id").asLong(0L);
                String elemType = elem.path("type").asText("");
                String elemKey = elemType + ":" + osmId;
                String name = tags.path("name").asText(null);
                boolean isBridge = tags.has("bridge") && !"no".equalsIgnoreCase(tags.path("bridge").asText(""));

                // 1. Surface patches (water polygons/rivers, roads by class, railway, vegetation, farmland, meadows, cliffs, zones, power lines, barriers)
                SurfaceType patchType = matchOsmSurfaceType(tags);
                if (patchType != null && patchCount < MAX_OSM_PATCHES && seenPatchKeys.add(elemKey)) {
                    Map<String, Object> geojson = "relation".equals(elemType)
                            ? buildRelationGeometry(elem, patchType)
                            : (elem.has("geometry") && elem.get("geometry").isArray()
                                    ? buildOverpassGeometry(elem.get("geometry"), patchType, tags)
                                    : null);
                    if (geojson != null) {
                        String patchName = name != null && !name.isBlank()
                                ? name
                                : buildDefaultPatchName(patchType, tags, osmId);
                        Map<String, Object> props = new LinkedHashMap<>();
                        props.put("osmId", osmId);
                        putOsmTag(props, "highway", tags, "highway");
                        putOsmTag(props, "surface", tags, "surface");
                        putOsmTag(props, "lanes", tags, "lanes");
                        putOsmTag(props, "ref", tags, "ref");
                        putOsmTag(props, "railway", tags, "railway");
                        putOsmTag(props, "waterway", tags, "waterway");
                        putOsmTag(props, "water", tags, "water");
                        putOsmTag(props, "leafType", tags, "leaf_type");
                        putOsmTag(props, "landuse", tags, "landuse");
                        putOsmTag(props, "natural", tags, "natural");
                        putOsmTag(props, "leisure", tags, "leisure");
                        putOsmTag(props, "barrier", tags, "barrier");
                        putOsmTag(props, "power", tags, "power");
                        if (patchType == SurfaceType.FOREST || patchType == SurfaceType.TREE_ROW
                                || patchType == SurfaceType.ORCHARD || patchType == SurfaceType.SCRUB) {
                            double density = resolveOsmVegetationDensity(patchType, tags);
                            double canopyH = resolveOsmCanopyHeightM(patchType, tags);
                            props.put("density", density);
                            props.put("canopyHeightM", canopyH);
                            props.put("losOpacity", Math.round(Math.min(0.98, Math.max(0.25, density * 0.94)) * 100.0) / 100.0);
                        }
                        try {
                            boolean inserted = patchRepo.insertClipped(
                                    new MapSurfacePatchDto(
                                            UUID.randomUUID(), mapId, truncate(patchName, 160), patchType, geojson, props, now, now
                                    ),
                                    minLon, minLat, maxLon, maxLat
                            );
                            if (inserted) {
                                patchCount++;
                            }
                        } catch (Exception ignored) {
                            // Skip degenerate geometry without failing the entire import
                        }
                    }
                    if (!isBridge && !tags.has("building")) {
                        continue;
                    }
                }

                // 2. Match against catalog MapObjectTemplates via osmMatchTags (buildings, bridges, towers, checkpoints, fortifications)
                if (!seenObjKeys.add(elemKey)) {
                    continue;
                }
                Optional<MapObjectTemplateDto> matchedTpl = matchOsmObjectTemplate(tags, templates);
                if (matchedTpl.isPresent() && objCount < MAX_OSM_OBJECTS) {
                    double[] center = extractOverpassCenter(elem);
                    if (center == null) continue;
                    double lon = center[0];
                    double lat = center[1];
                    if (lon < minLon || lon > maxLon || lat < minLat || lat > maxLat) {
                        continue;
                    }
                    double elev = grid.sample(lon, lat);

                    Map<String, Object> overrideProps = new LinkedHashMap<>();
                    Double parsedHeight = parseOsmHeightMeters(tags);
                    if (parsedHeight != null) {
                        overrideProps.put("heightM", parsedHeight);
                    }
                    double rotationDeg = 0.0;
                    Map<String, Object> footprint = null;

                    if (isBridge && matchedTpl.get().category() == MapObjectCategory.BRIDGE) {
                        // Store full LineString bridge axis + exact span/width/class for 2D & 3D bridge rendering
                        if (elem.has("geometry") && elem.get("geometry").isArray()) {
                            footprint = buildLineStringGeometry(elem.get("geometry"));
                            double[] spanAndBearing = computeLineLengthAndBearing(elem.get("geometry"));
                            if (spanAndBearing != null) {
                                overrideProps.put("lengthM", Math.round(spanAndBearing[0] * 10.0) / 10.0);
                                rotationDeg = Math.round(spanAndBearing[1] * 10.0) / 10.0;
                            }
                        }
                        String bridgeClass = tags.has("railway") ? "RAILWAY"
                                : ("path".equals(tags.path("highway").asText("")) || "footway".equals(tags.path("highway").asText(""))
                                ? "FOOT" : "ROAD");
                        overrideProps.put("bridgeType", bridgeClass);
                        overrideProps.put("widthM", estimateBridgeWidthM(tags));
                        putOsmTag(overrideProps, "highway", tags, "highway");
                        putOsmTag(overrideProps, "railway", tags, "railway");
                        putOsmTag(overrideProps, "surface", tags, "surface");
                        putOsmTag(overrideProps, "lanes", tags, "lanes");
                        putOsmTag(overrideProps, "layer", tags, "layer");
                        putOsmTag(overrideProps, "ref", tags, "ref");
                    } else {
                        // Keep the OSM descriptors that drive 3D building shape & colour (data-driven, editable per object)
                        putOsmTag(overrideProps, "osmBuilding", tags, "building");
                        putOsmTag(overrideProps, "buildingLevels", tags, "building:levels");
                        putOsmTag(overrideProps, "roofShape", tags, "roof:shape");
                        putOsmTag(overrideProps, "roofLevels", tags, "roof:levels");
                        putOsmTag(overrideProps, "wallColor", tags, "building:colour");
                        putOsmTag(overrideProps, "roofColor", tags, "roof:colour");
                        putOsmTag(overrideProps, "wallMaterial", tags, "building:material");
                        putOsmTag(overrideProps, "roofMaterial", tags, "roof:material");
                        putOsmTag(overrideProps, "manMade", tags, "man_made");
                        putOsmTag(overrideProps, "power", tags, "power");

                        if (elem.has("geometry") && elem.get("geometry").isArray()) {
                            footprint = buildOverpassGeometry(elem.get("geometry"), SurfaceType.SOIL, tags);
                        }
                    }

                    String objName = (name != null && !name.isBlank())
                            ? name
                            : buildDefaultObjectName(matchedTpl.get(), tags, osmId);

                    objectRepo.insert(new MapObjectDto(
                            UUID.randomUUID(),
                            mapId,
                            matchedTpl.get().id(),
                            truncate(objName, 160),
                            "OSM",
                            osmId > 0 ? osmId : null,
                            lon, lat, Math.round(elev * 100.0) / 100.0,
                            rotationDeg, 1.0,
                            null, null, null,
                            overrideProps,
                            footprint,
                            now, now
                    ));
                    objCount++;
                }
            }

            return new OsmImportCounts(true, objCount, patchCount, fromCache ? "cache" : "ok");
        } catch (Exception ex) {
            log.warn("OSM Overpass parse/save failed for map {}: {}", mapId, ex.getMessage());
            return new OsmImportCounts(false, 0, 0, ex.getMessage());
        }
    }

    private static Map<String, Object> buildRelationGeometry(JsonNode relationElem, SurfaceType patchType) {
        JsonNode members = relationElem.path("members");
        if (!members.isArray()) return null;

        List<List<List<Double>>> outerWays = new ArrayList<>();
        List<List<List<Double>>> innerWays = new ArrayList<>();
        for (JsonNode member : members) {
            if (!"way".equals(member.path("type").asText())) continue;
            String role = member.path("role").asText("outer");
            boolean isOuter = role.isEmpty() || "outer".equals(role);
            boolean isInner = "inner".equals(role);
            if (!isOuter && !isInner) continue;
            JsonNode geom = member.path("geometry");
            if (!geom.isArray() || geom.size() < 2) continue;
            List<List<Double>> seg = new ArrayList<>();
            for (JsonNode pt : geom) {
                if (pt.has("lon") && pt.has("lat")) {
                    seg.add(List.of(pt.get("lon").asDouble(), pt.get("lat").asDouble()));
                }
            }
            if (seg.size() >= 2) {
                if (isOuter) outerWays.add(seg);
                else innerWays.add(seg);
            }
        }
        if (outerWays.isEmpty()) return null;

        // Stitch adjacent outer & inner ways into closed rings (supports islands inside reservoirs and clearings inside forests)
        List<List<List<Double>>> outerRings = stitchWays(outerWays);
        List<List<List<Double>>> innerRings = stitchWays(innerWays);

        List<List<List<List<Double>>>> polygons = new ArrayList<>();
        List<List<double[]>> outerRingsDouble = new ArrayList<>();
        for (List<List<Double>> ring : outerRings) {
            if (ring.size() < 3) continue;
            List<List<Double>> closedRing = new ArrayList<>(ring);
            if (!coordsClose(closedRing.get(0), closedRing.get(closedRing.size() - 1))) {
                closedRing.add(closedRing.get(0));
            }
            if (closedRing.size() >= 4) {
                List<List<List<Double>>> polyRings = new ArrayList<>();
                polyRings.add(closedRing);
                polygons.add(polyRings);
                List<double[]> dRing = new ArrayList<>(closedRing.size());
                for (List<Double> p : closedRing) {
                    dRing.add(new double[]{p.get(0), p.get(1)});
                }
                outerRingsDouble.add(dRing);
            }
        }

        // Attach inner rings (islands / holes) to their containing outer polygon
        for (List<List<Double>> hole : innerRings) {
            if (hole.size() < 3) continue;
            List<List<Double>> closedHole = new ArrayList<>(hole);
            if (!coordsClose(closedHole.get(0), closedHole.get(closedHole.size() - 1))) {
                closedHole.add(closedHole.get(0));
            }
            if (closedHole.size() < 4) continue;
            double testLon = closedHole.get(0).get(0);
            double testLat = closedHole.get(0).get(1);
            for (int i = 0; i < outerRingsDouble.size(); i++) {
                if (GeoMath.pointInRing(testLon, testLat, outerRingsDouble.get(i))) {
                    polygons.get(i).add(closedHole);
                    break;
                }
            }
        }

        if (polygons.isEmpty()) {
            if (patchType == SurfaceType.WATER) {
                Map<String, Object> ml = new LinkedHashMap<>();
                ml.put("type", "MultiLineString");
                ml.put("coordinates", outerWays);
                return ml;
            }
            return null;
        }
        if (polygons.size() == 1) {
            Map<String, Object> poly = new LinkedHashMap<>();
            poly.put("type", "Polygon");
            poly.put("coordinates", polygons.get(0));
            return poly;
        }
        Map<String, Object> mp = new LinkedHashMap<>();
        mp.put("type", "MultiPolygon");
        mp.put("coordinates", polygons);
        return mp;
    }

    private static boolean coordsClose(List<Double> a, List<Double> b) {
        return Math.abs(a.get(0) - b.get(0)) < 1e-6 && Math.abs(a.get(1) - b.get(1)) < 1e-6;
    }

    private static List<List<List<Double>>> stitchWays(List<List<List<Double>>> ways) {
        List<List<List<Double>>> remaining = new ArrayList<>();
        for (List<List<Double>> w : ways) {
            remaining.add(new ArrayList<>(w));
        }
        List<List<List<Double>>> result = new ArrayList<>();
        while (!remaining.isEmpty()) {
            List<List<Double>> current = remaining.remove(0);
            boolean merged = true;
            while (merged) {
                merged = false;
                List<Double> head = current.get(0);
                List<Double> tail = current.get(current.size() - 1);
                if (current.size() >= 4 && coordsClose(head, tail)) {
                    break;
                }
                for (int i = 0; i < remaining.size(); i++) {
                    List<List<Double>> cand = remaining.get(i);
                    List<Double> cHead = cand.get(0);
                    List<Double> cTail = cand.get(cand.size() - 1);
                    if (coordsClose(tail, cHead)) {
                        current.addAll(cand.subList(1, cand.size()));
                        remaining.remove(i);
                        merged = true;
                        break;
                    } else if (coordsClose(tail, cTail)) {
                        for (int k = cand.size() - 2; k >= 0; k--) {
                            current.add(cand.get(k));
                        }
                        remaining.remove(i);
                        merged = true;
                        break;
                    } else if (coordsClose(head, cTail)) {
                        List<List<Double>> joined = new ArrayList<>(cand.size() + current.size());
                        joined.addAll(cand);
                        joined.addAll(current.subList(1, current.size()));
                        current = joined;
                        remaining.remove(i);
                        merged = true;
                        break;
                    } else if (coordsClose(head, cHead)) {
                        List<List<Double>> joined = new ArrayList<>(cand.size() + current.size());
                        for (int k = cand.size() - 1; k >= 1; k--) {
                            joined.add(cand.get(k));
                        }
                        joined.addAll(current);
                        current = joined;
                        remaining.remove(i);
                        merged = true;
                        break;
                    }
                }
            }
            result.add(current);
        }
        return result;
    }

    private static SurfaceType matchOsmSurfaceType(JsonNode tags) {
        if (tags.has("railway")) {
            String rw = tags.path("railway").asText("");
            if (!rw.isBlank() && !"platform".equals(rw) && !"station".equals(rw)) {
                return SurfaceType.RAILWAY;
            }
        }
        if (tags.has("highway")) {
            String hw = tags.path("highway").asText("");
            String surface = tags.path("surface").asText("").toLowerCase(Locale.ROOT);
            boolean pavedSurface = surface.equals("asphalt") || surface.equals("concrete")
                    || surface.equals("paved") || surface.equals("paving_stones") || surface.equals("cobblestone");
            boolean majorRoad = hw.equals("motorway") || hw.equals("trunk") || hw.equals("primary")
                    || hw.equals("secondary") || hw.equals("tertiary") || hw.endsWith("_link");
            boolean unpavedRoad = hw.equals("track") || hw.equals("path") || hw.equals("footway") || hw.equals("bridleway");
            if (pavedSurface || (majorRoad && !unpavedRoad && !surface.equals("unpaved") && !surface.equals("dirt") && !surface.equals("ground"))) {
                return SurfaceType.ASPHALT;
            }
            return SurfaceType.ROAD;
        }
        String landuse = tags.path("landuse").asText("");
        String natural = tags.path("natural").asText("");
        String leisure = tags.path("leisure").asText("");
        String power = tags.path("power").asText("");

        if ("line".equals(power) || "minor_line".equals(power)) {
            return SurfaceType.POWER_LINE;
        }
        if ("fence".equals(tags.path("barrier").asText(""))
                || "wall".equals(tags.path("barrier").asText(""))
                || "hedge".equals(tags.path("barrier").asText(""))
                || "retaining_wall".equals(tags.path("barrier").asText(""))) {
            return SurfaceType.BARRIER;
        }
        if ("forest".equals(landuse) || "wood".equals(natural)) {
            return SurfaceType.FOREST;
        }
        if ("tree_row".equals(natural)) {
            return SurfaceType.TREE_ROW;
        }
        if ("scrub".equals(natural) || "heath".equals(natural)) {
            return SurfaceType.SCRUB;
        }
        if ("orchard".equals(landuse) || "vineyard".equals(landuse)) {
            return SurfaceType.ORCHARD;
        }
        if ("wetland".equals(natural)) {
            return SurfaceType.SWAMP;
        }
        if ("water".equals(natural) || "reservoir".equals(landuse) || tags.has("waterway")) {
            return SurfaceType.WATER;
        }
        if ("beach".equals(natural) || "sand".equals(natural) || "shingle".equals(natural)) {
            return SurfaceType.BEACH_SAND;
        }
        if ("cliff".equals(natural) || "bare_rock".equals(natural) || "scree".equals(natural) || "quarry".equals(landuse)) {
            return SurfaceType.ROCK_CLIFF;
        }
        if ("farmland".equals(landuse) || "allotments".equals(landuse) || "farmyard".equals(landuse)) {
            return SurfaceType.FARMLAND;
        }
        if ("grassland".equals(natural) || "meadow".equals(landuse) || "grass".equals(landuse)
                || "park".equals(leisure) || "garden".equals(leisure) || "pitch".equals(leisure)) {
            return SurfaceType.MEADOW;
        }
        if ("residential".equals(landuse) || "industrial".equals(landuse) || "commercial".equals(landuse)
                || "retail".equals(landuse) || "cemetery".equals(landuse) || "military".equals(landuse)
                || "substation".equals(power) || "marina".equals(leisure)) {
            return SurfaceType.URBAN_ZONE;
        }
        if ("administrative".equals(tags.path("boundary").asText(""))) {
            return SurfaceType.BORDER_LINE;
        }
        return null;
    }

    private static Optional<MapObjectTemplateDto> matchOsmObjectTemplate(
            JsonNode tags, List<MapObjectTemplateDto> templates
    ) {
        // Explicit bridge check (any bridge=* other than 'no', including viaduct/cantilever)
        if (tags.has("bridge") && !"no".equalsIgnoreCase(tags.path("bridge").asText(""))) {
            Optional<MapObjectTemplateDto> bridgeTpl = templates.stream()
                    .filter(t -> t.category() == MapObjectCategory.BRIDGE)
                    .findFirst();
            if (bridgeTpl.isPresent()) {
                return bridgeTpl;
            }
        }
        // Towers, masts & high-voltage power towers
        String manMade = tags.path("man_made").asText("");
        if ("tower".equals(manMade) || "mast".equals(manMade)
                || "communications_tower".equals(manMade) || "water_tower".equals(manMade)
                || "tower".equals(tags.path("power").asText(""))) {
            Optional<MapObjectTemplateDto> towerTpl = templates.stream()
                    .filter(t -> t.category() == MapObjectCategory.OBSERVATION_TOWER)
                    .findFirst();
            if (towerTpl.isPresent()) {
                return towerTpl;
            }
        }
        for (MapObjectTemplateDto tpl : templates) {
            for (String matchTag : tpl.physics().osmMatchTags()) {
                int eq = matchTag.indexOf('=');
                if (eq <= 0) continue;
                String k = matchTag.substring(0, eq);
                String v = matchTag.substring(eq + 1);
                if (tags.has(k) && ("*".equals(v) || v.equalsIgnoreCase(tags.get(k).asText()))) {
                    return Optional.of(tpl);
                }
            }
        }
        // Fallback for any other building=* value: prefer the template that handles generic building=yes
        if (tags.has("building")) {
            Optional<MapObjectTemplateDto> generic = templates.stream()
                    .filter(t -> t.category() == MapObjectCategory.BUILDING)
                    .filter(t -> t.physics().osmMatchTags().contains("building=yes"))
                    .findFirst();
            if (generic.isPresent()) {
                return generic;
            }
            return templates.stream()
                    .filter(t -> t.category() == MapObjectCategory.BUILDING)
                    .findFirst();
        }
        return Optional.empty();
    }

    private static double[] extractOverpassCenter(JsonNode elem) {
        if (elem.has("lon") && elem.has("lat")) {
            return new double[]{elem.get("lon").asDouble(), elem.get("lat").asDouble()};
        }
        if (elem.has("center")) {
            JsonNode c = elem.get("center");
            if (c.has("lon") && c.has("lat")) {
                return new double[]{c.get("lon").asDouble(), c.get("lat").asDouble()};
            }
        }
        if (elem.has("geometry") && elem.get("geometry").isArray() && !elem.get("geometry").isEmpty()) {
            double sumLon = 0.0, sumLat = 0.0;
            int count = 0;
            for (JsonNode pt : elem.get("geometry")) {
                if (pt.has("lon") && pt.has("lat")) {
                    sumLon += pt.get("lon").asDouble();
                    sumLat += pt.get("lat").asDouble();
                    count++;
                }
            }
            if (count > 0) {
                return new double[]{sumLon / count, sumLat / count};
            }
        }
        return null;
    }

    private static Map<String, Object> buildOverpassGeometry(JsonNode geomArray, SurfaceType type, JsonNode tags) {
        List<List<Double>> coords = new ArrayList<>();
        for (JsonNode pt : geomArray) {
            if (pt.has("lon") && pt.has("lat")) {
                coords.add(List.of(pt.get("lon").asDouble(), pt.get("lat").asDouble()));
            }
        }
        if (coords.size() < 2) return null;

        boolean closed = coords.size() >= 4
                && coordsClose(coords.get(0), coords.get(coords.size() - 1));
        boolean preferPolygon = switch (type) {
            case FOREST, SCRUB, ORCHARD, MEADOW, FARMLAND, SWAMP, BEACH_SAND, URBAN_ZONE, SOIL -> true;
            case WATER -> closed || "water".equals(tags.path("natural").asText(""))
                    || "riverbank".equals(tags.path("waterway").asText(""))
                    || "reservoir".equals(tags.path("landuse").asText(""));
            case ROCK_CLIFF -> closed || "quarry".equals(tags.path("landuse").asText(""))
                    || "bare_rock".equals(tags.path("natural").asText(""));
            default -> false;
        };

        Map<String, Object> out = new LinkedHashMap<>();
        if (preferPolygon && coords.size() >= 3) {
            if (!closed) {
                coords.add(coords.get(0));
            }
            out.put("type", "Polygon");
            out.put("coordinates", List.of(coords));
        } else {
            out.put("type", "LineString");
            out.put("coordinates", coords);
        }
        return out;
    }

    private static Map<String, Object> buildLineStringGeometry(JsonNode geomArray) {
        List<List<Double>> coords = new ArrayList<>();
        for (JsonNode pt : geomArray) {
            if (pt.has("lon") && pt.has("lat")) {
                coords.add(List.of(pt.get("lon").asDouble(), pt.get("lat").asDouble()));
            }
        }
        if (coords.size() < 2) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "LineString");
        out.put("coordinates", coords);
        return out;
    }

    private static double[] computeLineLengthAndBearing(JsonNode geomArray) {
        List<double[]> pts = new ArrayList<>();
        for (JsonNode pt : geomArray) {
            if (pt.has("lon") && pt.has("lat")) {
                pts.add(new double[]{pt.get("lon").asDouble(), pt.get("lat").asDouble()});
            }
        }
        if (pts.size() < 2) return null;
        double totalM = 0.0;
        for (int i = 0; i < pts.size() - 1; i++) {
            totalM += GeoMath.haversineDistanceM(pts.get(i)[0], pts.get(i)[1], pts.get(i + 1)[0], pts.get(i + 1)[1]);
        }
        double[] first = pts.get(0);
        double[] last = pts.get(pts.size() - 1);
        double refLat = 0.5 * (first[1] + last[1]);
        double dx = (last[0] - first[0]) * GeoMath.metersPerDegreeLon(refLat);
        double dy = (last[1] - first[1]) * GeoMath.metersPerDegreeLat(refLat);
        double bearingDeg = (Math.toDegrees(Math.atan2(dx, dy)) + 360.0) % 360.0;
        return new double[]{Math.max(4.0, totalM), bearingDeg};
    }

    private static double estimateBridgeWidthM(JsonNode tags) {
        if (tags.has("railway")) return 6.0;
        String hw = tags.path("highway").asText("");
        return switch (hw) {
            case "motorway", "trunk" -> 14.0;
            case "primary", "secondary" -> 10.5;
            case "tertiary" -> 8.0;
            case "unclassified", "residential", "living_street", "service" -> 6.5;
            case "track" -> 4.5;
            case "path", "footway", "bridleway" -> 2.5;
            default -> 7.5;
        };
    }

    private static String buildDefaultPatchName(SurfaceType type, JsonNode tags, long osmId) {
        String ref = tags.path("ref").asText("");
        if (!ref.isBlank()) {
            return switch (type) {
                case ASPHALT, ROAD -> "Дорога " + ref;
                case RAILWAY -> "Залізниця " + ref;
                default -> type.name() + " " + ref;
            };
        }
        return switch (type) {
            case ASPHALT -> "Траса (" + tags.path("highway").asText("asphalt") + ") #" + osmId;
            case ROAD -> "Дорога (" + tags.path("highway").asText("track") + ") #" + osmId;
            case RAILWAY -> "Залізниця (" + tags.path("railway").asText("rail") + ") #" + osmId;
            case FOREST -> "Ліс #" + osmId;
            case TREE_ROW -> "Лісосмуга #" + osmId;
            case SCRUB -> "Чагарник #" + osmId;
            case ORCHARD -> "Сад #" + osmId;
            case MEADOW -> "Лука / трава #" + osmId;
            case FARMLAND -> "Поле / угіддя #" + osmId;
            case WATER -> "Водойма / річка #" + osmId;
            case SWAMP -> "Болото / плавні #" + osmId;
            case BEACH_SAND -> "Пляж / пісок #" + osmId;
            case ROCK_CLIFF -> "Скелі / кар'єр #" + osmId;
            case URBAN_ZONE -> "Зона (" + tags.path("landuse").asText("urban") + ") #" + osmId;
            case POWER_LINE -> "ЛЕП #" + osmId;
            case BARRIER -> "Огородження #" + osmId;
            default -> type.name() + " (OSM #" + osmId + ")";
        };
    }

    private static String buildDefaultObjectName(MapObjectTemplateDto tpl, JsonNode tags, long osmId) {
        if (tpl.category() == MapObjectCategory.BRIDGE) {
            String ref = tags.path("ref").asText("");
            String kind = tags.has("railway") ? "Залізничний міст"
                    : ("path".equals(tags.path("highway").asText("")) || "footway".equals(tags.path("highway").asText(""))
                    ? "Пішохідний міст" : "Автомобільний міст");
            return ref.isBlank() ? kind + " #" + osmId : kind + " (" + ref + ")";
        }
        if (tpl.category() == MapObjectCategory.OBSERVATION_TOWER && "tower".equals(tags.path("power").asText(""))) {
            return "Опора ЛЕП #" + osmId;
        }
        return tpl.name() + " #" + osmId;
    }

    private static void putOsmTag(Map<String, Object> target, String propKey, JsonNode tags, String osmKey) {
        JsonNode node = tags.get(osmKey);
        if (node == null || node.isNull()) return;
        String value = node.asText("").trim();
        if (value.isEmpty() || value.length() > 64) return;
        target.put(propKey, value);
    }

    private static double resolveOsmVegetationDensity(SurfaceType type, JsonNode tags) {
        String raw = tags.path("density").asText(tags.path("wood:density").asText(tags.path("wood").asText(""))).toLowerCase(Locale.ROOT);
        if ("dense".equals(raw) || "high".equals(raw)) return 0.95;
        if ("sparse".equals(raw) || "low".equals(raw) || "open".equals(raw)) return 0.45;
        if ("medium".equals(raw) || "moderate".equals(raw)) return 0.72;
        return switch (type) {
            case FOREST -> 0.88;
            case TREE_ROW -> 0.92;
            case SCRUB -> 0.78;
            case ORCHARD -> 0.68;
            default -> 0.75;
        };
    }

    private static double resolveOsmCanopyHeightM(SurfaceType type, JsonNode tags) {
        Double parsed = parseOsmHeightMeters(tags);
        if (parsed != null && parsed >= 1.5 && parsed <= 45.0) {
            return parsed;
        }
        return switch (type) {
            case FOREST -> 16.0;
            case TREE_ROW -> 12.5;
            case ORCHARD -> 5.2;
            case SCRUB -> 2.8;
            default -> 12.0;
        };
    }

    private static Double parseOsmHeightMeters(JsonNode tags) {
        if (tags.has("height")) {
            String raw = tags.get("height").asText("").replace("m", "").trim();
            try {
                double h = Double.parseDouble(raw);
                if (h > 0.5 && h < 500.0) return h;
            } catch (NumberFormatException ignored) {
            }
        }
        if (tags.has("building:levels")) {
            try {
                double levels = Double.parseDouble(tags.get("building:levels").asText("").trim());
                if (levels >= 1.0 && levels <= 100.0) {
                    return Math.round(levels * 3.2 * 10.0) / 10.0;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    public static void validateBbox(double minLon, double minLat, double maxLon, double maxLat) {
        if (!Double.isFinite(minLon) || !Double.isFinite(minLat)
                || !Double.isFinite(maxLon) || !Double.isFinite(maxLat)) {
            throw new ValidationException("INVALID_BBOX", "Bounding box coordinates must be finite numbers");
        }
        if (minLon < -180.0 || maxLon > 180.0 || minLat < -85.0 || maxLat > 85.0) {
            throw new ValidationException("INVALID_BBOX", "Bounding box coordinates out of WGS84 range");
        }
        if (minLon >= maxLon || minLat >= maxLat) {
            throw new ValidationException("INVALID_BBOX", "minLon < maxLon and minLat < maxLat are required");
        }
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }
}
