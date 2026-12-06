package ua.talos.gis.internal.service;

import org.springframework.stereotype.Service;
import ua.talos.catalog.api.CatalogQueryService;
import ua.talos.catalog.api.MapObjectCategory;
import ua.talos.catalog.api.MapObjectPhysics;
import ua.talos.catalog.api.MapObjectTemplateDto;
import ua.talos.catalog.api.MobilityDomain;
import ua.talos.catalog.api.PassabilityType;
import ua.talos.gis.api.ElevationSampleDto;
import ua.talos.gis.api.LosBlockingPoint;
import ua.talos.gis.api.LosBlockingReason;
import ua.talos.gis.api.LosProfileSample;
import ua.talos.gis.api.LosResultDto;
import ua.talos.gis.api.MapObjectDto;
import ua.talos.gis.api.MapSurfacePatchDto;
import ua.talos.gis.api.PathResultDto;
import ua.talos.gis.api.PathWaypoint;
import ua.talos.gis.api.RadioHorizonResultDto;
import ua.talos.gis.api.SurfaceType;
import ua.talos.gis.api.TerrainMapDto;
import ua.talos.gis.api.ViewshedResultDto;
import ua.talos.gis.internal.persistence.MapObjectRepository;
import ua.talos.gis.internal.persistence.MapSurfacePatchRepository;
import ua.talos.gis.internal.persistence.TerrainMapRepository;
import ua.talos.shared.api.ResourceNotFoundException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;

/**
 * Authoritative server-side geomathematics engine:
 * bilinear elevation sampling, 3D LOS (with 4/3 Earth curvature, 3D object hitboxes, and forest canopy),
 * polar Viewshed, RF Radio Horizon + 1st Fresnel zone clearance, and terrain-aware corridor A* / HPA* routing.
 */
@Service
public class TerrainMathService {

    private static final double DEFAULT_FOREST_CANOPY_M = 14.0;
    private static final double DEFAULT_LINE_HALF_WIDTH_M = 14.0;

    private final TerrainMapRepository mapRepo;
    private final MapObjectRepository objectRepo;
    private final MapSurfacePatchRepository patchRepo;
    private final TerrainGridStore gridStore;
    private final CatalogQueryService catalogQueryService;

    public TerrainMathService(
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

    public ElevationSampleDto sampleElevation(UUID mapId, double lon, double lat) {
        TerrainMapDto map = requireMap(mapId);
        TerrainGridStore.LoadedHeightGrid grid = gridStore.loadGrid(map);
        double elevationM = grid.sample(lon, lat);
        List<SurfaceType> surfaceTypes = patchRepo.findSurfaceTypesAtPoint(mapId, lon, lat);
        SurfaceType dominant = resolveDominantSurface(surfaceTypes);
        return new ElevationSampleDto(lon, lat, round2(elevationM), dominant);
    }

    public LosResultDto computeLos(
            UUID mapId,
            double fromLon,
            double fromLat,
            double fromHeightM,
            double toLon,
            double toLat,
            double toHeightM,
            int samples
    ) {
        TerrainMapDto map = requireMap(mapId);
        TerrainGridStore.LoadedHeightGrid grid = gridStore.loadGrid(map);
        List<MapObjectDto> objects = objectRepo.findByMapId(mapId);
        List<MapSurfacePatchDto> patches = patchRepo.findByMapId(mapId);
        Map<UUID, MapObjectTemplateDto> templatesById = indexTemplates();

        return computeLosCore(grid, objects, templatesById, patches,
                fromLon, fromLat, fromHeightM, toLon, toLat, toHeightM, samples);
    }

    public ViewshedResultDto computeViewshed(
            UUID mapId,
            double observerLon,
            double observerLat,
            double observerHeightM,
            double targetHeightM,
            double radiusM,
            int radialRays,
            int rings
    ) {
        TerrainMapDto map = requireMap(mapId);
        TerrainGridStore.LoadedHeightGrid grid = gridStore.loadGrid(map);
        List<MapObjectDto> objects = objectRepo.findByMapId(mapId);
        List<MapSurfacePatchDto> patches = patchRepo.findByMapId(mapId);
        Map<UUID, MapObjectTemplateDto> templatesById = indexTemplates();

        return computeViewshedCore(grid, objects, templatesById, patches,
                observerLon, observerLat, observerHeightM, targetHeightM, radiusM, radialRays, rings);
    }

    public RadioHorizonResultDto computeRadioHorizon(
            UUID mapId,
            double fromLon,
            double fromLat,
            double fromAntennaM,
            double toLon,
            double toLat,
            double toAntennaM,
            double frequencyMhz
    ) {
        TerrainMapDto map = requireMap(mapId);
        TerrainGridStore.LoadedHeightGrid grid = gridStore.loadGrid(map);
        List<MapObjectDto> objects = objectRepo.findByMapId(mapId);
        List<MapSurfacePatchDto> patches = patchRepo.findByMapId(mapId);
        Map<UUID, MapObjectTemplateDto> templatesById = indexTemplates();

        return computeRadioHorizonCore(grid, objects, templatesById, patches,
                fromLon, fromLat, fromAntennaM, toLon, toLat, toAntennaM, frequencyMhz);
    }

    public PathResultDto computePath(
            UUID mapId,
            double fromLon,
            double fromLat,
            double toLon,
            double toLat,
            MobilityDomain mobilityDomain,
            double maxSlopeDeg,
            double vehicleWeightTons,
            boolean amphibious,
            boolean avoidMinefields
    ) {
        TerrainMapDto map = requireMap(mapId);
        TerrainGridStore.LoadedHeightGrid grid = gridStore.loadGrid(map);
        List<MapObjectDto> objects = objectRepo.findByMapId(mapId);
        List<MapSurfacePatchDto> patches = patchRepo.findByMapId(mapId);
        Map<UUID, MapObjectTemplateDto> templatesById = indexTemplates();

        return computePathCore(grid, objects, templatesById, patches,
                fromLon, fromLat, toLon, toLat,
                mobilityDomain, maxSlopeDeg, vehicleWeightTons, amphibious, avoidMinefields);
    }

    // ==================== Core Pure Geomathematics Engines ====================

    public static LosResultDto computeLosCore(
            TerrainGridStore.LoadedHeightGrid grid,
            List<MapObjectDto> objects,
            Map<UUID, MapObjectTemplateDto> templatesById,
            List<MapSurfacePatchDto> patches,
            double fromLon,
            double fromLat,
            double fromHeightM,
            double toLon,
            double toLat,
            double toHeightM,
            int requestedSamples
    ) {
        double distanceM = GeoMath.haversineDistanceM(fromLon, fromLat, toLon, toLat);
        int steps = requestedSamples > 0
                ? GeoMath.clampInt(requestedSamples, 8, 1000)
                : GeoMath.clampInt((int) Math.ceil(distanceM / 15.0), 48, 300);

        double startTerrainM = grid.sample(fromLon, fromLat);
        double endTerrainM = grid.sample(toLon, toLat);
        double z0 = startTerrainM + Math.max(0.0, fromHeightM);
        double z1 = endTerrainM + Math.max(0.0, toHeightM);

        double maxCurvatureDropM = (distanceM * distanceM) / (8.0 * GeoMath.EFFECTIVE_EARTH_RADIUS_M);

        List<EffectiveObject> candidateObjects = prepareCandidateObjectsForSegment(
                objects, templatesById, grid, fromLon, fromLat, toLon, toLat
        );
        List<PreparedPatch> preparedPatches = preparePatches(patches);

        double refLat = 0.5 * (fromLat + toLat);
        double mLon = GeoMath.metersPerDegreeLon(refLat);
        double mLat = GeoMath.metersPerDegreeLat(refLat);
        double stepDistM = distanceM / steps;

        boolean blocked = false;
        LosBlockingReason blockingReason = LosBlockingReason.NONE;
        LosBlockingPoint blockingPoint = null;
        UUID blockingObjectId = null;
        String blockingObjectName = null;
        double blockingDistanceM = Double.POSITIVE_INFINITY;

        double forestPenetrationM = 0.0;
        List<LosProfileSample> profile = new ArrayList<>(steps + 1);

        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double lon = fromLon + (toLon - fromLon) * t;
            double lat = fromLat + (toLat - fromLat) * t;
            double d1 = distanceM * t;
            double d2 = distanceM - d1;

            double terrainM = grid.sample(lon, lat);
            double curvatureDropM = (d1 * d2) / (2.0 * GeoMath.EFFECTIVE_EARTH_RADIUS_M);
            double flatRayM = z0 + (z1 - z0) * t;
            double rayHeightM = flatRayM - curvatureDropM;

            SurfaceType surfaceType = sampleSurfaceFromPrepared(preparedPatches, lon, lat);
            double obstacleTopM = terrainM;

            boolean interior = i > 0 && i < steps;

            // Check terrain & Earth curvature obstruction
            if (interior && terrainM > rayHeightM) {
                if (!blocked) {
                    blocked = true;
                    blockingReason = terrainM <= flatRayM ? LosBlockingReason.CURVATURE : LosBlockingReason.TERRAIN;
                    blockingPoint = new LosBlockingPoint(lon, lat, round2(terrainM));
                    blockingDistanceM = d1;
                }
            }

            // Check 3D object hitboxes along sample point
            if (interior) {
                for (EffectiveObject eo : candidateObjects) {
                    if (!eo.blocksLos() || eo.losOpacity() < 0.5) continue;
                    if (eo.containsLocalPoint(lon, lat, mLon, mLat)) {
                        double objTop = eo.topElevationM();
                        if (objTop > obstacleTopM) {
                            obstacleTopM = objTop;
                        }
                        if (objTop > rayHeightM && (!blocked || d1 < blockingDistanceM)) {
                            blocked = true;
                            blockingReason = LosBlockingReason.OBJECT;
                            blockingPoint = new LosBlockingPoint(lon, lat, round2(objTop));
                            blockingObjectId = eo.object().id();
                            blockingObjectName = eo.object().name();
                            blockingDistanceM = d1;
                        }
                    }
                }
            }

            // Check forest patches canopy obstruction
            if (interior && (surfaceType == SurfaceType.FOREST || surfaceType == SurfaceType.TREE_ROW || surfaceType == SurfaceType.ORCHARD)) {
                double canopyHeight = resolveForestCanopyHeight(preparedPatches, lon, lat);
                double canopyTop = terrainM + canopyHeight;
                if (canopyTop > obstacleTopM) {
                    obstacleTopM = canopyTop;
                }
                if (canopyTop > rayHeightM) {
                    forestPenetrationM += stepDistM;
                    double opacity = resolveForestOpacity(preparedPatches, lon, lat);
                    if ((forestPenetrationM >= 35.0 || opacity >= 0.88) && !blocked) {
                        blocked = true;
                        blockingReason = LosBlockingReason.FOREST;
                        blockingPoint = new LosBlockingPoint(lon, lat, round2(canopyTop));
                        blockingDistanceM = d1;
                    }
                }
            }

            profile.add(new LosProfileSample(
                    round2(d1), lon, lat,
                    round2(terrainM), round2(obstacleTopM), round2(rayHeightM),
                    round2(curvatureDropM), surfaceType
            ));
        }

        // Exact continuous ray-hitbox sweep so narrow buildings/walls cannot slip between sample points
        if (distanceM > 1.0) {
            double segDx = (toLon - fromLon) * mLon;
            double segDy = (toLat - fromLat) * mLat;
            double segLenSq = segDx * segDx + segDy * segDy;
            if (segLenSq > 1e-6) {
                for (EffectiveObject eo : candidateObjects) {
                    if (!eo.blocksLos() || eo.losOpacity() < 0.5) continue;
                    double ox = (eo.object().lon() - fromLon) * mLon;
                    double oy = (eo.object().lat() - fromLat) * mLat;
                    double tClosest = GeoMath.clamp((ox * segDx + oy * segDy) / segLenSq, 0.0, 1.0);
                    if (tClosest <= 0.005 || tClosest >= 0.995) continue;

                    double cLon = fromLon + (toLon - fromLon) * tClosest;
                    double cLat = fromLat + (toLat - fromLat) * tClosest;
                    if (eo.containsLocalPoint(cLon, cLat, mLon, mLat)) {
                        double d1 = distanceM * tClosest;
                        double d2 = distanceM - d1;
                        double curv = (d1 * d2) / (2.0 * GeoMath.EFFECTIVE_EARTH_RADIUS_M);
                        double rayH = z0 + (z1 - z0) * tClosest - curv;
                        double objTop = eo.topElevationM();
                        if (objTop > rayH && d1 < blockingDistanceM) {
                            blocked = true;
                            blockingReason = LosBlockingReason.OBJECT;
                            blockingPoint = new LosBlockingPoint(cLon, cLat, round2(objTop));
                            blockingObjectId = eo.object().id();
                            blockingObjectName = eo.object().name();
                            blockingDistanceM = d1;
                        }
                    }
                }
            }
        }

        return new LosResultDto(
                !blocked,
                round2(distanceM),
                round2(maxCurvatureDropM),
                blocked ? blockingReason : LosBlockingReason.NONE,
                blocked ? blockingPoint : null,
                blockingReason == LosBlockingReason.OBJECT ? blockingObjectId : null,
                blockingReason == LosBlockingReason.OBJECT ? blockingObjectName : null,
                profile
        );
    }

    public static ViewshedResultDto computeViewshedCore(
            TerrainGridStore.LoadedHeightGrid grid,
            List<MapObjectDto> objects,
            Map<UUID, MapObjectTemplateDto> templatesById,
            List<MapSurfacePatchDto> patches,
            double observerLon,
            double observerLat,
            double observerHeightM,
            double targetHeightM,
            double radiusM,
            int requestedRays,
            int requestedRings
    ) {
        int rays = GeoMath.clampInt(requestedRays <= 0 ? 72 : requestedRays, 12, 180);
        int rings = GeoMath.clampInt(requestedRings <= 0 ? 20 : requestedRings, 4, 60);
        double clampedRadius = GeoMath.clamp(radiusM <= 0 ? 2000.0 : radiusM, 50.0, 50_000.0);

        double obsBaseZ = grid.sample(observerLon, observerLat);
        double obsAbsZ = obsBaseZ + Math.max(0.5, observerHeightM);
        double tgtH = Math.max(0.0, targetHeightM);

        double mLon = GeoMath.metersPerDegreeLon(observerLat);
        double mLat = GeoMath.metersPerDegreeLat(observerLat);
        double radDegLon = clampedRadius / mLon;
        double radDegLat = clampedRadius / mLat;

        // Filter objects within radius
        List<EffectiveObject> nearObjects = new ArrayList<>();
        for (MapObjectDto obj : objects) {
            if (Math.abs(obj.lon() - observerLon) <= radDegLon + 0.002
                    && Math.abs(obj.lat() - observerLat) <= radDegLat + 0.002) {
                EffectiveObject eo = toEffectiveObject(obj, templatesById.get(obj.templateId()), grid);
                if (eo.blocksLos() && eo.losOpacity() >= 0.5) {
                    nearObjects.add(eo);
                }
            }
        }
        List<PreparedPatch> forestPatches = preparePatches(patches).stream()
                .filter(p -> p.patch().surfaceType() == SurfaceType.FOREST
                        || p.patch().surfaceType() == SurfaceType.TREE_ROW
                        || p.patch().surfaceType() == SurfaceType.ORCHARD)
                .toList();

        double dTheta = (2.0 * Math.PI) / rays;
        double ringStep = clampedRadius / rings;
        int totalCells = rays * rings;
        int visibleCells = 0;

        List<Map<String, Object>> features = new ArrayList<>();

        for (int rayIdx = 0; rayIdx < rays; rayIdx++) {
            double theta = rayIdx * dTheta;
            double cosT = Math.cos(theta);
            double sinT = Math.sin(theta);

            double maxSlope = Double.NEGATIVE_INFINITY;
            boolean[] ringVisible = new boolean[rings];

            for (int r = 0; r < rings; r++) {
                double dist = (r + 0.5) * ringStep;
                double lon = observerLon + (dist * cosT) / mLon;
                double lat = observerLat + (dist * sinT) / mLat;

                if (lon < grid.minLon() || lon > grid.maxLon() || lat < grid.minLat() || lat > grid.maxLat()) {
                    ringVisible[r] = false;
                    continue;
                }

                double terrainM = grid.sample(lon, lat);
                double curvDrop = (dist * dist) / (2.0 * GeoMath.EFFECTIVE_EARTH_RADIUS_M);
                double targetAngle = (terrainM + tgtH - curvDrop - obsAbsZ) / dist;

                if (targetAngle >= maxSlope) {
                    ringVisible[r] = true;
                    visibleCells++;
                }

                // Compute blocking horizon height at this ring (terrain + buildings + forest)
                double obsTop = terrainM;
                for (EffectiveObject eo : nearObjects) {
                    if (eo.containsLocalPoint(lon, lat, mLon, mLat)) {
                        obsTop = Math.max(obsTop, eo.topElevationM());
                    }
                }
                for (PreparedPatch fp : forestPatches) {
                    if (fp.geom().containsOrNear(lon, lat, 4.0)) {
                        obsTop = Math.max(obsTop, terrainM + fp.canopyHeightM());
                        break;
                    }
                }
                double horizonAngle = (obsTop - curvDrop - obsAbsZ) / dist;
                if (horizonAngle > maxSlope) {
                    maxSlope = horizonAngle;
                }
            }

            // Merge contiguous visible rings along this ray into clean wedge polygons
            double theta0 = theta - dTheta * 0.5;
            double theta1 = theta + dTheta * 0.5;
            int startRing = -1;
            for (int r = 0; r <= rings; r++) {
                boolean vis = r < rings && ringVisible[r];
                if (vis && startRing < 0) {
                    startRing = r;
                } else if (!vis && startRing >= 0) {
                    double rInner = startRing * ringStep;
                    double rOuter = r * ringStep;
                    features.add(buildWedgeFeature(observerLon, observerLat, mLon, mLat, rInner, rOuter, theta0, theta1));
                    startRing = -1;
                }
            }
        }

        double visiblePct = totalCells > 0 ? round2((visibleCells * 100.0) / totalCells) : 0.0;
        Map<String, Object> featureCollection = new LinkedHashMap<>();
        featureCollection.put("type", "FeatureCollection");
        featureCollection.put("features", features);

        return new ViewshedResultDto(
                observerLon, observerLat, observerHeightM, clampedRadius,
                visibleCells, totalCells, visiblePct, featureCollection
        );
    }

    public static RadioHorizonResultDto computeRadioHorizonCore(
            TerrainGridStore.LoadedHeightGrid grid,
            List<MapObjectDto> objects,
            Map<UUID, MapObjectTemplateDto> templatesById,
            List<MapSurfacePatchDto> patches,
            double fromLon,
            double fromLat,
            double fromAntennaM,
            double toLon,
            double toLat,
            double toAntennaM,
            double frequencyMhz
    ) {
        double freqMhz = frequencyMhz > 0.1 ? frequencyMhz : 150.0;
        double lambdaM = GeoMath.SPEED_OF_LIGHT_MS / (freqMhz * 1_000_000.0);

        double h1 = Math.max(0.5, fromAntennaM);
        double h2 = Math.max(0.5, toAntennaM);
        double radioHorizonM = Math.sqrt(2.0 * GeoMath.EFFECTIVE_EARTH_RADIUS_M * h1)
                + Math.sqrt(2.0 * GeoMath.EFFECTIVE_EARTH_RADIUS_M * h2);

        LosResultDto los = computeLosCore(
                grid, objects, templatesById, patches,
                fromLon, fromLat, h1, toLon, toLat, h2, 0
        );

        double distM = los.distanceM();
        double minClearanceM = Double.POSITIVE_INFINITY;
        double worstFresnelRatio = Double.POSITIVE_INFINITY;

        List<LosProfileSample> profile = los.profile();
        for (int i = 1; i < profile.size() - 1; i++) {
            LosProfileSample s = profile.get(i);
            double d1 = s.distanceM();
            double d2 = Math.max(0.0, distM - d1);
            double clearanceM = s.rayHeightM() - s.obstacleTopM();
            minClearanceM = Math.min(minClearanceM, clearanceM);

            double fresnelR = distM > 1.0 ? Math.sqrt(lambdaM * d1 * d2 / distM) : 0.0;
            if (fresnelR > 1e-4) {
                worstFresnelRatio = Math.min(worstFresnelRatio, clearanceM / fresnelR);
            }
        }

        if (!Double.isFinite(minClearanceM)) {
            minClearanceM = Math.min(h1, h2);
            worstFresnelRatio = 1.0;
        }

        boolean linkClear = los.visible() && worstFresnelRatio >= 0.6;

        return new RadioHorizonResultDto(
                linkClear,
                round2(distM),
                round2(radioHorizonM),
                round2(worstFresnelRatio),
                round2(minClearanceM),
                los.visible()
        );
    }

    public static PathResultDto computePathCore(
            TerrainGridStore.LoadedHeightGrid grid,
            List<MapObjectDto> objects,
            Map<UUID, MapObjectTemplateDto> templatesById,
            List<MapSurfacePatchDto> patches,
            double fromLon,
            double fromLat,
            double toLon,
            double toLat,
            MobilityDomain mobilityDomain,
            double requestedMaxSlopeDeg,
            double vehicleWeightTons,
            boolean amphibious,
            boolean avoidMinefields
    ) {
        MobilityDomain domain = mobilityDomain != null ? mobilityDomain : MobilityDomain.WHEELED;
        double maxSlope = requestedMaxSlopeDeg > 0 ? requestedMaxSlopeDeg : defaultMaxSlope(domain);
        double weightTons = Math.max(0.0, vehicleWeightTons);
        boolean canSwim = amphibious || domain == MobilityDomain.AMPHIBIOUS || domain == MobilityDomain.WATERCRAFT;

        double directDistM = GeoMath.haversineDistanceM(fromLon, fromLat, toLon, toLat);

        // Air domains fly directly over obstacles, water, and minefields
        if (domain == MobilityDomain.UAV_MULTIROTOR
                || domain == MobilityDomain.UAV_FIXED_WING
                || domain == MobilityDomain.HELICOPTER) {
            return buildAerialPath(grid, fromLon, fromLat, toLon, toLat, domain, directDistM);
        }

        if (domain == MobilityDomain.STATIC) {
            boolean samePoint = directDistM < 2.0;
            double elev = grid.sample(fromLon, fromLat);
            List<PathWaypoint> wps = samePoint ? List.of(new PathWaypoint(fromLon, fromLat, round2(elev))) : List.of();
            return new PathResultDto(samePoint, 0.0, 0.0, 0.0, false, List.of(), wps, buildLineGeoJson(wps));
        }

        // Hierarchical corridor framing for large maps (HPA*-style adaptive corridor)
        double spanLon = Math.abs(toLon - fromLon);
        double spanLat = Math.abs(toLat - fromLat);
        double mapSpanLon = grid.maxLon() - grid.minLon();
        double mapSpanLat = grid.maxLat() - grid.minLat();

        double refLat = 0.5 * (fromLat + toLat);
        double mLon = GeoMath.metersPerDegreeLon(refLat);
        double mLat = GeoMath.metersPerDegreeLat(refLat);

        double padLon = Math.max(spanLon * 0.35, 600.0 / mLon);
        double padLat = Math.max(spanLat * 0.35, 600.0 / mLat);
        // For tactical/micro maps, frame nearly the whole map so detours around long rivers/minefields always succeed
        if (Math.max(grid.widthM(), grid.heightM()) <= 20_000.0) {
            padLon = Math.max(padLon, mapSpanLon);
            padLat = Math.max(padLat, mapSpanLat);
        }

        double navMinLon = Math.max(grid.minLon(), Math.min(fromLon, toLon) - padLon);
        double navMaxLon = Math.min(grid.maxLon(), Math.max(fromLon, toLon) + padLon);
        double navMinLat = Math.max(grid.minLat(), Math.min(fromLat, toLat) - padLat);
        double navMaxLat = Math.min(grid.maxLat(), Math.max(fromLat, toLat) + padLat);

        int navCols = 80;
        int navRows = 80;
        double navWidthM = (navMaxLon - navMinLon) * mLon;
        double navHeightM = (navMaxLat - navMinLat) * mLat;
        double cellWM = navWidthM / Math.max(1, navCols - 1);
        double cellHM = navHeightM / Math.max(1, navRows - 1);
        double maxCellDimM = Math.max(cellWM, cellHM);

        int totalNodes = navCols * navRows;
        float[] cellElev = new float[totalNodes];
        double[] cellCost = new double[totalNodes];
        boolean[] cellBlocked = new boolean[totalNodes];
        boolean[] cellMinefield = new boolean[totalNodes];
        boolean[] cellWater = new boolean[totalNodes];
        String[] cellBridgeName = new String[totalNodes];

        Arrays.fill(cellCost, 1.0);

        List<PreparedPatch> preparedPatches = preparePatches(patches);
        List<EffectiveObject> effObjects = new ArrayList<>(objects.size());
        for (MapObjectDto obj : objects) {
            effObjects.add(toEffectiveObject(obj, templatesById.get(obj.templateId()), grid));
        }

        // Rasterize terrain elevation and surface patches onto nav grid
        for (int r = 0; r < navRows; r++) {
            double lat = navMaxLat - (r / (double) (navRows - 1)) * (navMaxLat - navMinLat);
            for (int c = 0; c < navCols; c++) {
                double lon = navMinLon + (c / (double) (navCols - 1)) * (navMaxLon - navMinLon);
                int idx = r * navCols + c;
                cellElev[idx] = (float) grid.sample(lon, lat);

                double lineTol = Math.max(DEFAULT_LINE_HALF_WIDTH_M, maxCellDimM * 0.65);
                boolean onRoad = false;
                boolean onRailway = false;
                boolean inWater = false;
                boolean inSwamp = false;
                boolean inForest = false;
                boolean inScrub = false;
                boolean inSand = false;
                boolean inCliff = false;
                boolean inBarrier = false;
                boolean inFarmland = false;
                boolean inMinefield = false;
                boolean inTrench = false;

                for (PreparedPatch pp : preparedPatches) {
                    if (!pp.geom().containsOrNear(lon, lat, lineTol)) continue;
                    switch (pp.patch().surfaceType()) {
                        case ROAD, ASPHALT -> onRoad = true;
                        case RAILWAY -> onRailway = true;
                        case WATER -> inWater = true;
                        case SWAMP -> inSwamp = true;
                        case FOREST, TREE_ROW, ORCHARD -> inForest = true;
                        case SCRUB -> inScrub = true;
                        case BEACH_SAND -> inSand = true;
                        case ROCK_CLIFF -> inCliff = true;
                        case BARRIER -> inBarrier = true;
                        case FARMLAND -> inFarmland = true;
                        case MINEFIELD -> inMinefield = true;
                        case TRENCH -> inTrench = true;
                        default -> {
                        }
                    }
                }

                cellWater[idx] = inWater;
                cellMinefield[idx] = inMinefield;

                if (domain == MobilityDomain.WATERCRAFT) {
                    if (!inWater) {
                        cellBlocked[idx] = true;
                    } else {
                        cellCost[idx] = 1.0;
                    }
                    continue;
                }

                if (inWater) {
                    if (canSwim) {
                        cellCost[idx] = 3.8;
                    } else {
                        cellBlocked[idx] = true;
                    }
                } else if (onRoad) {
                    cellCost[idx] = 0.55;
                } else if (inCliff) {
                    if (domain == MobilityDomain.INFANTRY) {
                        cellCost[idx] = 3.5;
                    } else {
                        cellBlocked[idx] = true;
                    }
                } else if (inSwamp) {
                    if (domain == MobilityDomain.WHEELED && weightTons > 15.0) {
                        cellBlocked[idx] = true;
                    } else {
                        cellCost[idx] = domain == MobilityDomain.INFANTRY ? 2.6 : 3.5;
                    }
                } else if (inForest) {
                    cellCost[idx] = switch (domain) {
                        case INFANTRY -> 1.5;
                        case TRACKED, AMPHIBIOUS -> 2.3;
                        default -> 3.0;
                    };
                } else if (inScrub) {
                    cellCost[idx] = switch (domain) {
                        case INFANTRY -> 1.35;
                        case TRACKED, AMPHIBIOUS -> 1.6;
                        default -> 2.1;
                    };
                } else if (inBarrier) {
                    cellCost[idx] = domain == MobilityDomain.INFANTRY ? 1.8 : 2.8;
                } else if (inSand) {
                    cellCost[idx] = domain == MobilityDomain.WHEELED ? 1.85 : 1.25;
                } else if (onRailway) {
                    cellCost[idx] = domain == MobilityDomain.WHEELED ? 1.9 : 1.25;
                } else if (inTrench) {
                    cellCost[idx] = domain == MobilityDomain.INFANTRY ? 1.15 : 2.5;
                } else if (inFarmland) {
                    cellCost[idx] = domain == MobilityDomain.WHEELED ? 1.15 : 1.05;
                }

                if (inMinefield) {
                    if (avoidMinefields) {
                        cellBlocked[idx] = true;
                    } else {
                        cellCost[idx] = Math.max(cellCost[idx], 3.5);
                    }
                }
            }
        }

        // Rasterize map objects (buildings block, bridges unlock water crossings with load check)
        for (EffectiveObject eo : effObjects) {
            boolean isBridge = eo.passability() == PassabilityType.BRIDGE_LOAD
                    || eo.category() == MapObjectCategory.BRIDGE;
            if (isBridge) {
                boolean supportsWeight = eo.bridgeCapacityTons() <= 0.0 || eo.bridgeCapacityTons() >= weightTons;
                if (!supportsWeight) {
                    continue;
                }
                // Mark core bridge deck and connect bank-to-bank across the narrowest water crossing axis
                double bridgeRadiusM = Math.max(Math.max(eo.lengthM(), eo.widthM()) * 0.60, maxCellDimM * 1.15);
                int bc = clampCoordToIdx(eo.object().lon(), navMinLon, navMaxLon, navCols, false);
                int br = clampCoordToIdx(eo.object().lat(), navMinLat, navMaxLat, navRows, true);
                int radCols = Math.max(1, (int) Math.ceil(bridgeRadiusM / Math.max(1.0, cellWM)));
                int radRows = Math.max(1, (int) Math.ceil(bridgeRadiusM / Math.max(1.0, cellHM)));

                for (int r = Math.max(0, br - radRows); r <= Math.min(navRows - 1, br + radRows); r++) {
                    double lat = navMaxLat - (r / (double) (navRows - 1)) * (navMaxLat - navMinLat);
                    for (int c = Math.max(0, bc - radCols); c <= Math.min(navCols - 1, bc + radCols); c++) {
                        double lon = navMinLon + (c / (double) (navCols - 1)) * (navMaxLon - navMinLon);
                        double d = GeoMath.haversineDistanceM(lon, lat, eo.object().lon(), eo.object().lat());
                        if (d <= bridgeRadiusM) {
                            int idx = r * navCols + c;
                            if (cellWater[idx] || d <= Math.max(eo.widthM(), maxCellDimM * 0.85)) {
                                cellBlocked[idx] = false;
                                cellCost[idx] = 0.60;
                                cellBridgeName[idx] = eo.object().name();
                            }
                        }
                    }
                }

                // Connect both banks along the shortest crossing axis (handles wide rivers & unoriented OSM bridges)
                int maxSpanCells = GeoMath.clampInt((int) Math.ceil(Math.max(eo.lengthM() * 2.0, 600.0) / Math.max(1.0, Math.min(cellWM, cellHM))), 4, 14);
                int[][] axes = {{0, 1}, {1, 0}, {1, 1}, {1, -1}};
                List<Integer> bestSpan = null;
                for (int[] axis : axes) {
                    List<Integer> span = traceBridgeCrossingAxis(bc, br, axis[0], axis[1], maxSpanCells, navCols, navRows, cellWater);
                    if (span != null && (bestSpan == null || span.size() < bestSpan.size())) {
                        bestSpan = span;
                    }
                }
                if (bestSpan != null) {
                    for (int idx : bestSpan) {
                        cellBlocked[idx] = false;
                        cellCost[idx] = 0.60;
                        cellBridgeName[idx] = eo.object().name();
                    }
                }
                continue;
            }

            if (eo.passability() == PassabilityType.IMPASSABLE) {
                int oc = clampCoordToIdx(eo.object().lon(), navMinLon, navMaxLon, navCols, false);
                int or = clampCoordToIdx(eo.object().lat(), navMinLat, navMaxLat, navRows, true);
                int radC = Math.max(0, (int) Math.floor((eo.widthM() * 0.5) / Math.max(1.0, cellWM)));
                int radR = Math.max(0, (int) Math.floor((eo.lengthM() * 0.5) / Math.max(1.0, cellHM)));
                for (int r = Math.max(0, or - radR); r <= Math.min(navRows - 1, or + radR); r++) {
                    for (int c = Math.max(0, oc - radC); c <= Math.min(navCols - 1, oc + radC); c++) {
                        int idx = r * navCols + c;
                        if (cellBridgeName[idx] == null) {
                            cellBlocked[idx] = true;
                        }
                    }
                }
            } else if (eo.passability() == PassabilityType.SLOW) {
                int oc = clampCoordToIdx(eo.object().lon(), navMinLon, navMaxLon, navCols, false);
                int or = clampCoordToIdx(eo.object().lat(), navMinLat, navMaxLat, navRows, true);
                int idx = or * navCols + oc;
                cellCost[idx] = Math.max(cellCost[idx], 1.8);
            }
        }

        int startC = clampCoordToIdx(fromLon, navMinLon, navMaxLon, navCols, false);
        int startR = clampCoordToIdx(fromLat, navMinLat, navMaxLat, navRows, true);
        int goalC = clampCoordToIdx(toLon, navMinLon, navMaxLon, navCols, false);
        int goalR = clampCoordToIdx(toLat, navMinLat, navMaxLat, navRows, true);

        int startIdx = startR * navCols + startC;
        int goalIdx = goalR * navCols + goalC;

        // Ensure start/goal cells aren't accidentally blocked by a nearby building footprint
        if (!cellWater[startIdx] && !(cellMinefield[startIdx] && avoidMinefields)) {
            cellBlocked[startIdx] = false;
        }
        if (!cellWater[goalIdx] && !(cellMinefield[goalIdx] && avoidMinefields)) {
            cellBlocked[goalIdx] = false;
        }
        if (cellBlocked[startIdx] || cellBlocked[goalIdx]) {
            return unreachableResult();
        }

        // 8-neighbor A* search
        double[] gScore = new double[totalNodes];
        int[] cameFrom = new int[totalNodes];
        boolean[] closed = new boolean[totalNodes];
        Arrays.fill(gScore, Double.POSITIVE_INFINITY);
        Arrays.fill(cameFrom, -1);

        gScore[startIdx] = 0.0;
        PriorityQueue<long[]> open = new PriorityQueue<>(Comparator.comparingDouble(a -> Double.longBitsToDouble(a[1])));
        open.add(new long[]{startIdx, Double.doubleToRawLongBits(heuristicM(startC, startR, goalC, goalR, cellWM, cellHM))});

        int[] dCol = {-1, 0, 1, -1, 1, -1, 0, 1};
        int[] dRow = {-1, -1, -1, 0, 0, 1, 1, 1};
        double diagM = Math.hypot(cellWM, cellHM);
        double[] stepMeters = {diagM, cellHM, diagM, cellWM, cellWM, diagM, cellHM, diagM};

        boolean found = false;
        while (!open.isEmpty()) {
            int curr = (int) open.poll()[0];
            if (closed[curr]) continue;
            if (curr == goalIdx) {
                found = true;
                break;
            }
            closed[curr] = true;

            int cr = curr / navCols;
            int cc = curr % navCols;
            double currElev = cellElev[curr];

            for (int k = 0; k < 8; k++) {
                int nc = cc + dCol[k];
                int nr = cr + dRow[k];
                if (nc < 0 || nc >= navCols || nr < 0 || nr >= navRows) continue;
                int next = nr * navCols + nc;
                if (closed[next] || cellBlocked[next]) continue;

                // Prevent diagonal corner cutting through two blocked orthogonal neighbors
                if (dCol[k] != 0 && dRow[k] != 0) {
                    if (cellBlocked[cr * navCols + nc] && cellBlocked[nr * navCols + cc]) {
                        continue;
                    }
                }

                double stepM = stepMeters[k];
                double dz = Math.abs(cellElev[next] - currElev);
                double slopeDeg = Math.toDegrees(Math.atan2(dz, Math.max(0.5, stepM)));
                if (domain != MobilityDomain.WATERCRAFT && slopeDeg > maxSlope) {
                    continue;
                }

                double slopePenalty = 1.0 + (slopeDeg / Math.max(10.0, maxSlope)) * 0.45;
                double moveCost = stepM * cellCost[next] * slopePenalty;
                double tentativeG = gScore[curr] + moveCost;
                if (tentativeG < gScore[next]) {
                    cameFrom[next] = curr;
                    gScore[next] = tentativeG;
                    double f = tentativeG + heuristicM(nc, nr, goalC, goalR, cellWM, cellHM);
                    open.add(new long[]{next, Double.doubleToRawLongBits(f)});
                }
            }
        }

        if (!found) {
            return unreachableResult();
        }

        // Reconstruct raw cell index path
        List<Integer> rawPath = new ArrayList<>();
        for (int curr = goalIdx; curr != -1; curr = cameFrom[curr]) {
            rawPath.add(curr);
        }
        Collections.reverse(rawPath);

        // Compute stats along full cell path before simplification
        double totalDistanceM = 0.0;
        double estimatedDurationSec = 0.0;
        double maxObservedSlope = 0.0;
        boolean crossesMinefield = false;
        Set<String> usedBridges = new LinkedHashSet<>();
        double nominalSpeedMs = nominalOffroadSpeedMs(domain);

        List<PathWaypoint> fullWaypoints = new ArrayList<>(rawPath.size());
        for (int i = 0; i < rawPath.size(); i++) {
            int idx = rawPath.get(i);
            int r = idx / navCols;
            int c = idx % navCols;
            double lon = (i == 0) ? fromLon
                    : (i == rawPath.size() - 1 ? toLon : navMinLon + (c / (double) (navCols - 1)) * (navMaxLon - navMinLon));
            double lat = (i == 0) ? fromLat
                    : (i == rawPath.size() - 1 ? toLat : navMaxLat - (r / (double) (navRows - 1)) * (navMaxLat - navMinLat));
            double elev = (i == 0 || i == rawPath.size() - 1) ? grid.sample(lon, lat) : cellElev[idx];
            fullWaypoints.add(new PathWaypoint(lon, lat, round2(elev)));

            if (cellMinefield[idx]) {
                crossesMinefield = true;
            }
            if (cellBridgeName[idx] != null) {
                usedBridges.add(cellBridgeName[idx]);
            }

            if (i > 0) {
                PathWaypoint prev = fullWaypoints.get(i - 1);
                double segDist = GeoMath.haversineDistanceM(prev.lon(), prev.lat(), lon, lat);
                totalDistanceM += segDist;
                double slopeDeg = segDist > 0.5
                        ? Math.toDegrees(Math.atan2(Math.abs(elev - prev.elevationM()), segDist))
                        : 0.0;
                maxObservedSlope = Math.max(maxObservedSlope, slopeDeg);
                double localSpeed = nominalSpeedMs / Math.max(0.45, cellCost[idx]);
                estimatedDurationSec += segDist / Math.max(0.3, localSpeed);
            }
        }

        List<PathWaypoint> simplified = simplifyWaypoints(fullWaypoints, rawPath, cellBridgeName);

        return new PathResultDto(
                true,
                round2(totalDistanceM),
                round2(estimatedDurationSec),
                round2(maxObservedSlope),
                crossesMinefield,
                List.copyOf(usedBridges),
                simplified,
                buildLineGeoJson(simplified)
        );
    }

    // ==================== Helpers ====================

    private TerrainMapDto requireMap(UUID mapId) {
        return mapRepo.findById(mapId)
                .orElseThrow(() -> new ResourceNotFoundException("MAP_NOT_FOUND", "Terrain map not found: " + mapId));
    }

    private Map<UUID, MapObjectTemplateDto> indexTemplates() {
        Map<UUID, MapObjectTemplateDto> map = new HashMap<>();
        for (MapObjectTemplateDto tpl : catalogQueryService.listMapObjectTemplates()) {
            map.put(tpl.id(), tpl);
        }
        return map;
    }

    private record EffectiveObject(
            MapObjectDto object,
            MapObjectCategory category,
            double heightM,
            double widthM,
            double lengthM,
            boolean blocksLos,
            double losOpacity,
            PassabilityType passability,
            double bridgeCapacityTons,
            double baseElevationM,
            double cosNegRot,
            double sinNegRot
    ) {
        double topElevationM() {
            return baseElevationM + heightM;
        }

        double boundingRadiusM() {
            return Math.hypot(widthM * 0.5, lengthM * 0.5);
        }

        boolean containsLocalPoint(double lon, double lat, double mLon, double mLat) {
            double dx = (lon - object.lon()) * mLon;
            double dy = (lat - object.lat()) * mLat;
            double localX = dx * cosNegRot - dy * sinNegRot;
            double localY = dx * sinNegRot + dy * cosNegRot;
            return Math.abs(localX) <= widthM * 0.5 && Math.abs(localY) <= lengthM * 0.5;
        }
    }

    private static EffectiveObject toEffectiveObject(
            MapObjectDto obj,
            MapObjectTemplateDto tpl,
            TerrainGridStore.LoadedHeightGrid grid
    ) {
        MapObjectPhysics base = tpl != null ? tpl.physics() : MapObjectPhysics.defaultPhysics();
        MapObjectCategory cat = tpl != null ? tpl.category() : MapObjectCategory.OTHER;
        Map<String, Object> ov = obj.overrideProps() != null ? obj.overrideProps() : Map.of();

        double scale = obj.scale() > 0 ? obj.scale() : 1.0;
        double heightM = readDouble(ov, "heightM", base.heightM()) * scale;
        double widthM = readDouble(ov, "widthM", base.widthM()) * scale;
        double lengthM = readDouble(ov, "lengthM", base.lengthM()) * scale;
        boolean blocksLos = readBool(ov, "blocksLos", base.blocksLos());
        double losOpacity = readDouble(ov, "losOpacity", base.losOpacity());
        double bridgeCap = readDouble(ov, "bridgeCapacityTons", base.bridgeCapacityTons());
        PassabilityType passability = readPassability(ov, base.passability());

        double baseElev = Double.isFinite(obj.elevationM()) ? obj.elevationM() : grid.sample(obj.lon(), obj.lat());
        double rad = Math.toRadians(-obj.rotationDeg());
        return new EffectiveObject(
                obj, cat, heightM, widthM, lengthM, blocksLos, losOpacity, passability,
                bridgeCap, baseElev, Math.cos(rad), Math.sin(rad)
        );
    }

    private static List<EffectiveObject> prepareCandidateObjectsForSegment(
            List<MapObjectDto> objects,
            Map<UUID, MapObjectTemplateDto> templatesById,
            TerrainGridStore.LoadedHeightGrid grid,
            double fromLon, double fromLat, double toLon, double toLat
    ) {
        if (objects == null || objects.isEmpty()) return List.of();
        double minLon = Math.min(fromLon, toLon) - 0.004;
        double maxLon = Math.max(fromLon, toLon) + 0.004;
        double minLat = Math.min(fromLat, toLat) - 0.004;
        double maxLat = Math.max(fromLat, toLat) + 0.004;

        List<EffectiveObject> out = new ArrayList<>();
        for (MapObjectDto obj : objects) {
            if (obj.lon() < minLon || obj.lon() > maxLon || obj.lat() < minLat || obj.lat() > maxLat) {
                continue;
            }
            EffectiveObject eo = toEffectiveObject(obj, templatesById.get(obj.templateId()), grid);
            double distToRay = GeoMath.pointToSegmentDistanceM(obj.lon(), obj.lat(), fromLon, fromLat, toLon, toLat);
            if (distToRay <= eo.boundingRadiusM() + 15.0) {
                out.add(eo);
            }
        }
        return out;
    }

    private record PreparedPatch(
            MapSurfacePatchDto patch,
            GeoMath.ParsedGeometry geom,
            double canopyHeightM,
            double losOpacity
    ) {
    }

    private static List<PreparedPatch> preparePatches(List<MapSurfacePatchDto> patches) {
        if (patches == null || patches.isEmpty()) return List.of();
        List<PreparedPatch> out = new ArrayList<>(patches.size());
        for (MapSurfacePatchDto p : patches) {
            GeoMath.ParsedGeometry g = GeoMath.parseGeoJsonGeometry(p.geojson());
            double defaultCanopy = switch (p.surfaceType()) {
                case ORCHARD -> 5.2;
                case SCRUB -> 2.8;
                case TREE_ROW -> 12.5;
                default -> DEFAULT_FOREST_CANOPY_M;
            };
            double canopyH = readDouble(p.props(), "canopyHeightM", defaultCanopy);
            double density = readDouble(p.props(), "density", 0.85);
            double losOp = readDouble(p.props(), "losOpacity", Math.min(0.98, Math.max(0.25, density * 0.92)));
            out.add(new PreparedPatch(p, g, canopyH, losOp));
        }
        return out;
    }

    private static SurfaceType sampleSurfaceFromPrepared(List<PreparedPatch> patches, double lon, double lat) {
        List<SurfaceType> matched = null;
        for (PreparedPatch pp : patches) {
            if (pp.geom().containsOrNear(lon, lat, DEFAULT_LINE_HALF_WIDTH_M)) {
                if (matched == null) matched = new ArrayList<>(2);
                matched.add(pp.patch().surfaceType());
            }
        }
        return matched == null ? SurfaceType.SOIL : resolveDominantSurface(matched);
    }

    private static double resolveForestCanopyHeight(List<PreparedPatch> patches, double lon, double lat) {
        for (PreparedPatch pp : patches) {
            SurfaceType st = pp.patch().surfaceType();
            if ((st == SurfaceType.FOREST || st == SurfaceType.TREE_ROW || st == SurfaceType.ORCHARD)
                    && pp.geom().containsOrNear(lon, lat, 5.0)) {
                return st == SurfaceType.ORCHARD ? Math.min(pp.canopyHeightM(), 5.5) : pp.canopyHeightM();
            }
        }
        return DEFAULT_FOREST_CANOPY_M;
    }

    private static double resolveForestOpacity(List<PreparedPatch> patches, double lon, double lat) {
        for (PreparedPatch pp : patches) {
            SurfaceType st = pp.patch().surfaceType();
            if ((st == SurfaceType.FOREST || st == SurfaceType.TREE_ROW || st == SurfaceType.ORCHARD)
                    && pp.geom().containsOrNear(lon, lat, 5.0)) {
                return pp.losOpacity();
            }
        }
        return 0.72;
    }

    public static SurfaceType resolveDominantSurface(List<SurfaceType> types) {
        if (types == null || types.isEmpty()) {
            return SurfaceType.SOIL;
        }
        SurfaceType best = SurfaceType.SOIL;
        int bestPrio = -1;
        for (SurfaceType st : types) {
            int prio = surfacePriority(st);
            if (prio > bestPrio) {
                bestPrio = prio;
                best = st;
            }
        }
        return best;
    }

    private static int surfacePriority(SurfaceType st) {
        return switch (st) {
            case MINEFIELD -> 100;
            case WATER -> 90;
            case KSS -> 85;
            case TRENCH -> 80;
            case ASPHALT, ROAD -> 75;
            case RAILWAY -> 73;
            case SWAMP -> 70;
            case ROCK_CLIFF -> 68;
            case FIRE -> 65;
            case CONTAMINATION -> 60;
            case BARRIER -> 55;
            case FOREST, TREE_ROW -> 50;
            case ORCHARD -> 46;
            case SCRUB -> 43;
            case BORDER_LINE -> 40;
            case POWER_LINE -> 35;
            case BEACH_SAND -> 30;
            case URBAN_ZONE -> 22;
            case FARMLAND -> 18;
            case MEADOW -> 15;
            case SOIL -> 10;
        };
    }

    private static Map<String, Object> buildWedgeFeature(
            double obsLon, double obsLat, double mLon, double mLat,
            double rInner, double rOuter, double theta0, double theta1
    ) {
        List<List<Double>> ring = new ArrayList<>(5);
        ring.add(List.of(obsLon + (rInner * Math.cos(theta0)) / mLon, obsLat + (rInner * Math.sin(theta0)) / mLat));
        ring.add(List.of(obsLon + (rOuter * Math.cos(theta0)) / mLon, obsLat + (rOuter * Math.sin(theta0)) / mLat));
        ring.add(List.of(obsLon + (rOuter * Math.cos(theta1)) / mLon, obsLat + (rOuter * Math.sin(theta1)) / mLat));
        ring.add(List.of(obsLon + (rInner * Math.cos(theta1)) / mLon, obsLat + (rInner * Math.sin(theta1)) / mLat));
        ring.add(ring.get(0));

        Map<String, Object> geom = new LinkedHashMap<>();
        geom.put("type", "Polygon");
        geom.put("coordinates", List.of(ring));

        Map<String, Object> feat = new LinkedHashMap<>();
        feat.put("type", "Feature");
        feat.put("properties", Map.of("visible", true));
        feat.put("geometry", geom);
        return feat;
    }

    private static PathResultDto buildAerialPath(
            TerrainGridStore.LoadedHeightGrid grid,
            double fromLon, double fromLat, double toLon, double toLat,
            MobilityDomain domain, double directDistM
    ) {
        int segs = GeoMath.clampInt((int) Math.ceil(directDistM / 300.0), 2, 24);
        double cruiseAgl = domain == MobilityDomain.HELICOPTER ? 120.0 : 80.0;
        List<PathWaypoint> wps = new ArrayList<>(segs + 1);
        for (int i = 0; i <= segs; i++) {
            double t = i / (double) segs;
            double lon = fromLon + (toLon - fromLon) * t;
            double lat = fromLat + (toLat - fromLat) * t;
            double elev = grid.sample(lon, lat) + cruiseAgl;
            wps.add(new PathWaypoint(lon, lat, round2(elev)));
        }
        double speedMs = nominalOffroadSpeedMs(domain);
        double durationSec = directDistM / Math.max(1.0, speedMs);
        return new PathResultDto(
                true,
                round2(directDistM),
                round2(durationSec),
                0.0,
                false,
                List.of(),
                wps,
                buildLineGeoJson(wps)
        );
    }

    private static PathResultDto unreachableResult() {
        return new PathResultDto(false, 0.0, 0.0, 0.0, false, List.of(), List.of(), buildLineGeoJson(List.of()));
    }

    private static Map<String, Object> buildLineGeoJson(List<PathWaypoint> waypoints) {
        List<List<Double>> coords = new ArrayList<>(waypoints.size());
        for (PathWaypoint wp : waypoints) {
            coords.add(List.of(wp.lon(), wp.lat(), wp.elevationM()));
        }
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("type", "LineString");
        line.put("coordinates", coords);
        return line;
    }

    private static List<PathWaypoint> simplifyWaypoints(
            List<PathWaypoint> full,
            List<Integer> rawPath,
            String[] cellBridgeName
    ) {
        if (full.size() <= 3) return full;
        List<PathWaypoint> out = new ArrayList<>();
        out.add(full.get(0));
        double prevDx = full.get(1).lon() - full.get(0).lon();
        double prevDy = full.get(1).lat() - full.get(0).lat();

        for (int i = 1; i < full.size() - 1; i++) {
            double dx = full.get(i + 1).lon() - full.get(i).lon();
            double dy = full.get(i + 1).lat() - full.get(i).lat();
            boolean onBridge = cellBridgeName[rawPath.get(i)] != null;
            double cross = Math.abs(prevDx * dy - prevDy * dx);
            if (onBridge || cross > 1e-11) {
                out.add(full.get(i));
                prevDx = dx;
                prevDy = dy;
            }
        }
        out.add(full.get(full.size() - 1));
        return out;
    }

    private static List<Integer> traceBridgeCrossingAxis(
            int bc, int br, int dc, int dr, int maxSpanCells, int navCols, int navRows, boolean[] cellWater
    ) {
        List<Integer> cells = new ArrayList<>();
        cells.add(br * navCols + bc);

        boolean reachedPosBank = false;
        for (int step = 1; step <= maxSpanCells; step++) {
            int c = bc + dc * step;
            int r = br + dr * step;
            if (c < 0 || c >= navCols || r < 0 || r >= navRows) break;
            int idx = r * navCols + c;
            cells.add(idx);
            if (!cellWater[idx]) {
                reachedPosBank = true;
                break;
            }
        }

        boolean reachedNegBank = false;
        for (int step = 1; step <= maxSpanCells; step++) {
            int c = bc - dc * step;
            int r = br - dr * step;
            if (c < 0 || c >= navCols || r < 0 || r >= navRows) break;
            int idx = r * navCols + c;
            cells.add(idx);
            if (!cellWater[idx]) {
                reachedNegBank = true;
                break;
            }
        }

        return (reachedPosBank && reachedNegBank) ? cells : null;
    }

    private static int clampCoordToIdx(double val, double min, double max, int count, boolean invert) {
        double span = max - min;
        double u = span > 1e-12 ? GeoMath.clamp((val - min) / span, 0.0, 1.0) : 0.5;
        if (invert) u = 1.0 - u;
        return GeoMath.clampInt((int) Math.round(u * (count - 1)), 0, count - 1);
    }

    private static double heuristicM(int c1, int r1, int c2, int r2, double cellWM, double cellHM) {
        // Admissible heuristic: scaled by 0.50 because road cells cost 0.55x
        return Math.hypot((c2 - c1) * cellWM, (r2 - r1) * cellHM) * 0.50;
    }

    private static double defaultMaxSlope(MobilityDomain domain) {
        return switch (domain) {
            case INFANTRY -> 42.0;
            case TRACKED, AMPHIBIOUS -> 32.0;
            case WHEELED -> 26.0;
            case UAV_MULTIROTOR, UAV_FIXED_WING, HELICOPTER -> 90.0;
            case WATERCRAFT -> 5.0;
            case STATIC -> 0.0;
        };
    }

    private static double nominalOffroadSpeedMs(MobilityDomain domain) {
        return switch (domain) {
            case INFANTRY -> 1.4;           // ~5 km/h
            case WHEELED -> 13.5;           // ~48 km/h offroad (~87 km/h on 0.55x road)
            case TRACKED, AMPHIBIOUS -> 11.5; // ~41 km/h offroad
            case UAV_MULTIROTOR -> 18.0;    // ~65 km/h
            case UAV_FIXED_WING -> 30.0;    // ~108 km/h
            case HELICOPTER -> 60.0;        // ~216 km/h
            case WATERCRAFT -> 8.0;         // ~29 km/h
            case STATIC -> 0.0;
        };
    }

    private static double readDouble(Map<String, Object> map, String key, double fallback) {
        if (map == null) return fallback;
        Object v = map.get(key);
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof String s) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    private static boolean readBool(Map<String, Object> map, String key, boolean fallback) {
        if (map == null) return fallback;
        Object v = map.get(key);
        if (v instanceof Boolean b) return b;
        if (v instanceof String s) return Boolean.parseBoolean(s);
        return fallback;
    }

    private static PassabilityType readPassability(Map<String, Object> map, PassabilityType fallback) {
        if (map == null) return fallback;
        Object v = map.get("passability");
        if (v instanceof String s) {
            try {
                return PassabilityType.valueOf(s);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return fallback;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
