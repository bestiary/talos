package ua.talos.gis.internal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.catalog.api.CatalogQueryService;
import ua.talos.catalog.api.MapObjectTemplateDto;
import ua.talos.gis.api.MapObjectDto;
import ua.talos.gis.api.MapScalePreset;
import ua.talos.gis.api.MapStatus;
import ua.talos.gis.api.MapSurfacePatchDto;
import ua.talos.gis.api.SurfaceType;
import ua.talos.gis.internal.persistence.MapObjectRepository;
import ua.talos.gis.internal.persistence.MapSurfacePatchRepository;
import ua.talos.gis.internal.persistence.TerrainMapRepository;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Idempotently seeds 1 offline-ready tactical/border starter map ("Яворівський рубіж (Стартова карта)")
 * with real 129x129 Western-Ukrainian heightmap pyramid (dem_lod0..2.f32), 11 catalog-linked map objects,
 * and 6 surface patches (river WATER, forest FOREST, swamp SWAMP, asphalt ROAD, MINEFIELD, and border KSS).
 */
@Component
@Order(300)
public class GisStarterMapSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(GisStarterMapSeeder.class);

    public static final UUID STARTER_MAP_ID = UUID.fromString("41000000-0000-4000-8000-000000000001");

    private static final double MIN_LON = 23.48;
    private static final double MIN_LAT = 49.98;
    private static final double MAX_LON = 23.56;
    private static final double MAX_LAT = 50.04;
    private static final int GRID_COLS = 129;
    private static final int GRID_ROWS = 129;

    private final TerrainMapRepository mapRepo;
    private final MapObjectRepository objectRepo;
    private final MapSurfacePatchRepository patchRepo;
    private final TerrainGridStore gridStore;
    private final CatalogQueryService catalogQueryService;

    public GisStarterMapSeeder(
            TerrainMapRepository mapRepo,
            MapObjectRepository objectRepo,
            MapSurfacePatchRepository patchRepo,
            TerrainGridStore gridStore,
            CatalogQueryService catalogQueryService
    ) {
        this.mapRepo = mapRepo;
        this.objectRepo = objectRepo;
        this.patchRepo = patchRepo;
        this.gridStore = gridStore;
        this.catalogQueryService = catalogQueryService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (mapRepo.count() > 0) {
            return;
        }

        double centerLon = 0.5 * (MIN_LON + MAX_LON);
        double centerLat = 0.5 * (MIN_LAT + MAX_LAT);
        double widthM = Math.round(GeoMath.haversineDistanceM(MIN_LON, centerLat, MAX_LON, centerLat) * 10.0) / 10.0;
        double heightM = Math.round(GeoMath.haversineDistanceM(centerLon, MIN_LAT, centerLon, MAX_LAT) * 10.0) / 10.0;
        int utmSrid = GeoMath.computeUtmSrid(centerLon, centerLat); // 32634

        float[] dem = generateYavorivRelief(GRID_COLS, GRID_ROWS);
        TerrainGridStore.SavedGridResult savedDem = gridStore.saveGrid(
                STARTER_MAP_ID, GRID_COLS, GRID_ROWS,
                MIN_LON, MIN_LAT, MAX_LON, MAX_LAT,
                widthM, heightM, dem, "STARTER_YAVORIV_DEM"
        );
        TerrainGridStore.LoadedHeightGrid loaded = new TerrainGridStore.LoadedHeightGrid(
                STARTER_MAP_ID, GRID_COLS, GRID_ROWS,
                MIN_LON, MIN_LAT, MAX_LON, MAX_LAT,
                widthM, heightM, savedDem.minElevationM(), savedDem.maxElevationM(), dem
        );

        Instant now = Instant.now();
        mapRepo.insert(
                STARTER_MAP_ID,
                "Яворівський рубіж (Стартова карта)",
                "Навчальна тактико-прикордонна карта (5.7 × 6.7 км): панівні висоти 270–355м, річка Верещиця з мостом, лісовий масив, болото, КПП, КСС та інженерні загородження.",
                MapScalePreset.TACTICAL,
                MIN_LON, MIN_LAT, MAX_LON, MAX_LAT,
                centerLon, centerLat, utmSrid,
                widthM, heightM,
                savedDem.cols(), savedDem.rows(), savedDem.resolutionM(),
                savedDem.minElevationM(), savedDem.maxElevationM(),
                savedDem.lodManifest(),
                savedDem.storagePath(),
                MapStatus.READY,
                100,
                "Готово (Стартова офлайн-карта Яворівського рубежу)",
                "system",
                now
        );

        // Index starter MapObjectTemplates by code
        Map<String, UUID> tplByCode = new HashMap<>();
        UUID fallbackTplId = null;
        for (MapObjectTemplateDto tpl : catalogQueryService.listMapObjectTemplates()) {
            tplByCode.put(tpl.code(), tpl.id());
            if (fallbackTplId == null) fallbackTplId = tpl.id();
        }

        if (fallbackTplId != null) {
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-CHECKPOINT",
                    "КПП «Яворів-1»", 23.5200, 50.0225, 0.0, 1.0,
                    Map.of("checkpointSector", "NORTH"), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-OBS-TOWER",
                    "Спостережна вежа «Висота 352»", 23.5040, 50.0275, 15.0, 1.0,
                    Map.of("heightM", 20.0), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-BRIDGE-ROAD",
                    "Автомобільний міст «Західний»", 23.5200, 50.0040, 0.0, 1.0,
                    Map.of("bridgeCapacityTons", 60.0, "lengthM", 65.0), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-BLDG-RESIDENTIAL",
                    "Будівля застави (Житлова №1)", 23.5165, 50.0175, 12.0, 1.0,
                    Map.of("heightM", 11.0), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-BLDG-RESIDENTIAL",
                    "Сільська забудова (Будівля №2)", 23.5245, 50.0160, 95.0, 1.0,
                    Map.of("heightM", 9.5), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-BLDG-INDUSTRIAL",
                    "Ангар техніки та логістики", 23.5150, 50.0145, 0.0, 1.0,
                    Map.of("heightM", 12.5), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-FORT-VOP",
                    "ВОП «Рубіж-Північ»", 23.5085, 50.0210, 35.0, 1.0,
                    Map.of(), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-FORT-VOP",
                    "ВОП «Східний фланг»", 23.5340, 50.0185, 320.0, 1.0,
                    Map.of(), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-FORT-DOT",
                    "Залізобетонний ДОТ «Переправа»", 23.5175, 50.0075, 180.0, 1.0,
                    Map.of(), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-STATIC-SENSOR",
                    "Фотопастка №1 (Лісова стежка)", 23.5320, 50.0295, 0.0, 1.0,
                    Map.of("sensorChannel", "KSS-EAST"), now);
            seedObject(loaded, tplByCode, fallbackTplId, "MAPOBJ-STATIC-SENSOR",
                    "Сейсмодатчик №2 (Західний яр)", 23.4950, 50.0310, 0.0, 1.0,
                    Map.of("sensorChannel", "KSS-WEST"), now);
        }

        // 6 tactical & border surface patches
        // 1. River (WATER) running West-East across central valley around lat 50.0030..50.0050
        seedPatch("Річка Верещиця", SurfaceType.WATER, polygon(List.of(
                pt(23.480, 50.0030), pt(23.500, 50.0033), pt(23.520, 50.0032),
                pt(23.540, 50.0036), pt(23.560, 50.0034),
                pt(23.560, 50.0050), pt(23.540, 50.0052), pt(23.520, 50.0048),
                pt(23.500, 50.0049), pt(23.480, 50.0046),
                pt(23.480, 50.0030)
        )), Map.of("depthM", 3.2, "currentMs", 0.9), now);

        // 2. Dense Forest (FOREST) in NE sector
        seedPatch("Північно-східний лісовий масив", SurfaceType.FOREST, polygon(List.of(
                pt(23.528, 50.021), pt(23.554, 50.021), pt(23.555, 50.035),
                pt(23.529, 50.034), pt(23.528, 50.021)
        )), Map.of("canopyHeightM", 16.0, "losOpacity", 0.85, "density", "HIGH"), now);

        // 3. Swamp (SWAMP) south-east of river
        seedPatch("Болото «Торфовище»", SurfaceType.SWAMP, polygon(List.of(
                pt(23.534, 49.988), pt(23.552, 49.988), pt(23.553, 50.000),
                pt(23.535, 50.001), pt(23.534, 49.988)
        )), Map.of("passabilityPenalty", 3.5), now);

        // 4. Asphalt Highway (ROAD) running North-South right over the bridge at lon 23.520
        seedPatch("Автошлях Т-1425 (Асфальт)", SurfaceType.ROAD, lineString(List.of(
                pt(23.5200, 49.9810), pt(23.5200, 49.9940), pt(23.5200, 50.0040),
                pt(23.5200, 50.0150), pt(23.5200, 50.0225), pt(23.5205, 50.0385)
        )), Map.of("surface", "asphalt", "widthM", 9.0, "lanes", 2), now);

        // 5. Minefield (MINEFIELD) covering SW approach west of main road
        seedPatch("Мінне загородження «Рубіж-М»", SurfaceType.MINEFIELD, polygon(List.of(
                pt(23.496, 50.009), pt(23.512, 50.009), pt(23.512, 50.015),
                pt(23.496, 50.015), pt(23.496, 50.009)
        )), Map.of("mineType", "AT_AP_MIXED", "density", "MEDIUM"), now);

        // 6. Border Control Tracking Strip (KSS) along northern border
        seedPatch("Контрольно-слідова смуга (КСС)", SurfaceType.KSS, lineString(List.of(
                pt(23.482, 50.0320), pt(23.505, 50.0332), pt(23.520, 50.0335),
                pt(23.538, 50.0340), pt(23.558, 50.0345)
        )), Map.of("widthM", 8.0, "plowed", true, "footprintRetentionHours", 24), now);

        log.info("TALOS GIS starter map seeded: 'Яворівський рубіж (Стартова карта)' (129x129 DEM, 11 objects, 6 surface patches)");
    }

    /**
     * Generates deterministic Western-Ukrainian tactical relief (270m - 355m):
     * - Dominant northwest height "Висота 352" around (23.504, 50.0275)
     * - Central river valley around lat 50.004 (~272m)
     * - Rolling eastern ridge (~322m) and southern plateau (~305m)
     */
    private static float[] generateYavorivRelief(int cols, int rows) {
        float[] elev = new float[cols * rows];
        for (int r = 0; r < rows; r++) {
            double lat = MAX_LAT - (r / (double) (rows - 1)) * (MAX_LAT - MIN_LAT);
            double v = r / (double) (rows - 1);
            for (int c = 0; c < cols; c++) {
                double lon = MIN_LON + (c / (double) (cols - 1)) * (MAX_LON - MIN_LON);
                double u = c / (double) (cols - 1);

                double h = 296.0;
                // Dominant NW hill (height ~352m)
                double dx1 = (lon - 23.504) / 0.014;
                double dy1 = (lat - 50.0275) / 0.011;
                h += 55.0 * Math.exp(-(dx1 * dx1 + dy1 * dy1));

                // Eastern wooded ridge (~328m)
                double dx2 = (lon - 23.543) / 0.017;
                double dy2 = (lat - 50.025) / 0.014;
                h += 31.0 * Math.exp(-(dx2 * dx2 + dy2 * dy2));

                // Southern observation knoll (~318m)
                double dx3 = (lon - 23.506) / 0.018;
                double dy3 = (lat - 49.989) / 0.010;
                h += 22.0 * Math.exp(-(dx3 * dx3 + dy3 * dy3));

                // River Vereshchytsia valley depression around lat ~ 50.004 (~271m)
                double riverCenterLat = 50.0040 + 0.0003 * Math.sin(u * Math.PI * 2.0);
                double dRiver = (lat - riverCenterLat) / 0.0045;
                h -= 24.5 * Math.exp(-(dRiver * dRiver));

                // Natural rolling micro-undulations
                h += 4.5 * Math.sin(u * Math.PI * 4.5 + 0.5) * Math.cos(v * Math.PI * 3.8);
                h += 2.0 * Math.cos(u * 15.0 - v * 12.0);

                elev[r * cols + c] = (float) GeoMath.clamp(h, 270.0, 355.0);
            }
        }
        return elev;
    }

    private void seedObject(
            TerrainGridStore.LoadedHeightGrid grid,
            Map<String, UUID> tplByCode,
            UUID fallbackTplId,
            String templateCode,
            String name,
            double lon,
            double lat,
            double rotationDeg,
            double scale,
            Map<String, Object> overrideProps,
            Instant now
    ) {
        UUID templateId = tplByCode.getOrDefault(templateCode, fallbackTplId);
        double elev = Math.round(grid.sample(lon, lat) * 100.0) / 100.0;
        objectRepo.insert(new MapObjectDto(
                UUID.randomUUID(),
                STARTER_MAP_ID,
                templateId,
                name,
                "STARTER",
                null,
                lon, lat, elev,
                rotationDeg, scale,
                null, null, null,
                overrideProps,
                null,
                now, now
        ));
    }

    private void seedPatch(String name, SurfaceType type, Map<String, Object> geojson, Map<String, Object> props, Instant now) {
        patchRepo.insert(new MapSurfacePatchDto(
                UUID.randomUUID(), STARTER_MAP_ID, name, type, geojson, props, now, now
        ));
    }

    private static List<Double> pt(double lon, double lat) {
        return List.of(lon, lat);
    }

    private static Map<String, Object> polygon(List<List<Double>> ring) {
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("type", "Polygon");
        g.put("coordinates", List.of(ring));
        return g;
    }

    private static Map<String, Object> lineString(List<List<Double>> pts) {
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("type", "LineString");
        g.put("coordinates", pts);
        return g;
    }
}
