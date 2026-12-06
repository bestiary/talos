package ua.talos.terrain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ua.talos.terrain.model.*;

import java.util.*;

public final class TerrainGenerator {

    private TerrainGenerator() {}

    public static TerrainMap generate(MapGenerateRequest req) {
        int gw = Math.max(32, Math.min(200, req.gridWidth() > 0 ? req.gridWidth() : 100));
        int gh = Math.max(32, Math.min(200, req.gridHeight() > 0 ? req.gridHeight() : 100));
        double cs = Math.max(10.0, Math.min(200.0, req.cellSizeM() > 0 ? req.cellSizeM() : 40.0));
        long seed = req.seed() != 0 ? req.seed() : System.currentTimeMillis();
        String preset = req.preset() != null ? req.preset().toUpperCase() : "HILLS_STEPPE";

        TerrainMap map = new TerrainMap();
        map.setId("map-" + UUID.randomUUID().toString().substring(0, 8));
        map.setName(req.name() != null && !req.name().isBlank() ? req.name() : "Нова карта");
        map.setDescription(req.description() != null ? req.description() : "Згенерована карта (" + preset + ")");
        map.setRegionType(preset);
        map.setGridWidth(gw);
        map.setGridHeight(gh);
        map.setCellSizeM(cs);
        map.setOriginLat(req.originLat() != 0 ? req.originLat() : 50.45);
        map.setOriginLon(req.originLon() != 0 ? req.originLon() : 30.52);

        double[] elev = new double[gw * gh];
        int[] surf = new int[gw * gh];

        switch (preset) {
            case "BORDER_FOREST" -> buildBorderForest(map, elev, surf, seed);
            case "RIVER_CROSSING" -> buildRiverCrossing(map, elev, surf, seed);
            case "URBAN_VILLAGE" -> buildUrbanVillage(map, elev, surf, seed);
            case "FLAT_BLANK" -> buildFlatBlank(elev, surf);
            default -> buildHillsSteppe(map, elev, surf, seed);
        }

        map.setElevations(elev);
        map.setSurfaces(surf);
        return map;
    }

    private static void buildFlatBlank(double[] elev, int[] surf) {
        Arrays.fill(elev, 120.0);
        Arrays.fill(surf, SurfaceType.OPEN.code);
    }

    private static void buildHillsSteppe(TerrainMap map, double[] elev, int[] surf, long seed) {
        int gw = map.getGridWidth();
        int gh = map.getGridHeight();
        double cs = map.getCellSizeM();
        for (int y = 0; y < gh; y++) {
            for (int x = 0; x < gw; x++) {
                double nx = (double) x / gw;
                double ny = (double) y / gh;
                double h = 110.0 + fbm(nx * 4.0, ny * 4.0, seed) * 65.0;
                elev[y * gw + x] = Math.round(h * 10.0) / 10.0;
                double forestN = fbm(nx * 7.5 + 11.3, ny * 7.5 + 3.1, seed + 17);
                surf[y * gw + x] = forestN > 0.63 ? SurfaceType.FOREST.code : SurfaceType.OPEN.code;
            }
        }
        // Main east-west road
        paintPolylineSurface(map, surf, List.of(
                new double[]{0, gh * cs * 0.52},
                new double[]{gw * cs * 0.45, gh * cs * 0.46},
                new double[]{gw * cs, gh * cs * 0.50}
        ), cs * 1.1, SurfaceType.ROAD.code);
        addSmallVillage(map, surf, gw * cs * 0.48, gh * cs * 0.46, 8, seed);
    }

    public static void buildRiverCrossing(TerrainMap map, double[] elev, int[] surf, long seed) {
        int gw = map.getGridWidth();
        int gh = map.getGridHeight();
        double cs = map.getCellSizeM();

        for (int y = 0; y < gh; y++) {
            double ny = (double) y / gh;
            double riverCenterX = gw * (0.50 + 0.08 * Math.sin(ny * Math.PI * 2.3 + 0.5));
            for (int x = 0; x < gw; x++) {
                double nx = (double) x / gw;
                double distToRiver = Math.abs(x - riverCenterX);
                double baseH = 125.0 + fbm(nx * 3.8, ny * 3.8, seed) * 58.0;

                // Tactical western heights (Blue defensive ridge) and eastern ridge
                double westRidge = Math.exp(-Math.pow((nx - 0.28) / 0.12, 2)) * 34.0;
                double eastRidge = Math.exp(-Math.pow((nx - 0.74) / 0.14, 2)) * 26.0;
                double valleyCut = Math.exp(-Math.pow(distToRiver / 6.5, 2)) * 42.0;

                double h = Math.max(85.0, baseH + westRidge + eastRidge - valleyCut);
                if (distToRiver < 2.2) {
                    h = 84.0;
                    surf[y * gw + x] = SurfaceType.WATER.code;
                } else {
                    double forestN = fbm(nx * 8.0 + 4.1, ny * 8.0 + 9.2, seed + 31);
                    if (forestN > 0.62 && distToRiver > 3.0) {
                        surf[y * gw + x] = SurfaceType.FOREST.code;
                    } else if (distToRiver < 4.0 && forestN > 0.45) {
                        surf[y * gw + x] = SurfaceType.SWAMP.code;
                    } else {
                        surf[y * gw + x] = SurfaceType.OPEN.code;
                    }
                }
                elev[y * gw + x] = Math.round(h * 10.0) / 10.0;
            }
        }

        // Shelter belts (лісосмуги) typical for Eastern Ukraine
        for (int r = 1; r <= 3; r++) {
            double yLine = gh * cs * (0.18 + r * 0.21);
            paintPolylineSurface(map, surf, List.of(
                    new double[]{gw * cs * 0.08, yLine},
                    new double[]{gw * cs * 0.38, yLine + 90}
            ), cs * 0.85, SurfaceType.FOREST.code);
            paintPolylineSurface(map, surf, List.of(
                    new double[]{gw * cs * 0.64, yLine - 60},
                    new double[]{gw * cs * 0.94, yLine + 40}
            ), cs * 0.85, SurfaceType.FOREST.code);
        }

        // Highway + 2 bridges
        double bridge1Y = gh * cs * 0.48;
        double bridge2Y = gh * cs * 0.24;
        paintRoadWithBridges(map, elev, surf, List.of(
                new double[]{0, bridge1Y + 120},
                new double[]{gw * cs * 0.35, bridge1Y},
                new double[]{gw * cs * 0.65, bridge1Y},
                new double[]{gw * cs, bridge1Y - 80}
        ), cs * 1.15);

        paintRoadWithBridges(map, elev, surf, List.of(
                new double[]{gw * cs * 0.15, 0},
                new double[]{gw * cs * 0.34, bridge2Y},
                new double[]{gw * cs * 0.68, bridge2Y},
                new double[]{gw * cs * 0.95, bridge2Y + 180}
        ), cs * 1.0);

        // Blue VOP (fortified trench line) + mine belt in front of river
        paintPolylineSurface(map, surf, List.of(
                new double[]{gw * cs * 0.33, gh * cs * 0.34},
                new double[]{gw * cs * 0.35, gh * cs * 0.46},
                new double[]{gw * cs * 0.34, gh * cs * 0.60}
        ), cs * 0.95, SurfaceType.TRENCH.code);

        paintPolylineSurface(map, surf, List.of(
                new double[]{gw * cs * 0.41, gh * cs * 0.36},
                new double[]{gw * cs * 0.42, gh * cs * 0.45}
        ), cs * 0.9, SurfaceType.MINEFIELD.code);
        paintPolylineSurface(map, surf, List.of(
                new double[]{gw * cs * 0.42, gh * cs * 0.52},
                new double[]{gw * cs * 0.40, gh * cs * 0.64}
        ), cs * 0.9, SurfaceType.MINEFIELD.code);

        // Village near main bridge on west bank
        addSmallVillage(map, surf, gw * cs * 0.30, bridge1Y - 120, 11, seed + 5);
        // Observation tower & bunker on western ridge
        map.getBuildings().add(new BuildingFeature(
                "bld-ksp-bunker", "КСП Батальйону (укриття)",
                gw * cs * 0.23, gh * cs * 0.49, 18, 12, 4.5, 10, "BUNKER", 0.8
        ));
    }

    public static void buildBorderForest(TerrainMap map, double[] elev, int[] surf, long seed) {
        int gw = map.getGridWidth();
        int gh = map.getGridHeight();
        double cs = map.getCellSizeM();

        for (int y = 0; y < gh; y++) {
            double ny = (double) y / gh;
            for (int x = 0; x < gw; x++) {
                double nx = (double) x / gw;
                double h = 140.0 + fbm(nx * 3.5, ny * 3.5, seed) * 48.0;
                elev[y * gw + x] = Math.round(h * 10.0) / 10.0;

                double forestN = fbm(nx * 6.0 + 2.5, ny * 6.0 + 7.1, seed + 99);
                double swampN = fbm(nx * 5.0 + 19.0, ny * 5.0 + 1.5, seed + 144);
                if (ny < 0.38 && forestN > 0.44) {
                    surf[y * gw + x] = SurfaceType.FOREST.code; // dense border woods
                } else if (forestN > 0.55) {
                    surf[y * gw + x] = SurfaceType.FOREST.code;
                } else if (swampN > 0.72 && ny > 0.22 && ny < 0.55) {
                    surf[y * gw + x] = SurfaceType.SWAMP.code;
                } else {
                    surf[y * gw + x] = SurfaceType.OPEN.code;
                }
            }
        }

        // State Border KSS (Контрольно-слідова смуга) running West-East near north (y ~ 22%)
        List<double[]> kssLine = new ArrayList<>();
        for (int i = 0; i <= 12; i++) {
            double px = (gw * cs) * (i / 12.0);
            double py = (gh * cs) * (0.22 + 0.04 * Math.sin(i * 0.7));
            kssLine.add(new double[]{px, py});
        }
        paintPolylineSurface(map, surf, kssLine, cs * 1.15, SurfaceType.KSS.code);

        // Patrol road parallel south of KSS
        List<double[]> patrolRoad = new ArrayList<>();
        for (double[] pt : kssLine) {
            patrolRoad.add(new double[]{pt[0], pt[1] + 220});
        }
        paintPolylineSurface(map, surf, patrolRoad, cs * 0.9, SurfaceType.ROAD.code);

        // North-South international highway through Border Checkpoint (КПП)
        paintPolylineSurface(map, surf, List.of(
                new double[]{gw * cs * 0.54, 0},
                new double[]{gw * cs * 0.52, gh * cs * 0.45},
                new double[]{gw * cs * 0.50, gh * cs}
        ), cs * 1.15, SurfaceType.ROAD.code);

        // Border village (прикордонне село)
        addSmallVillage(map, surf, gw * cs * 0.48, gh * cs * 0.64, 14, seed + 42);

        // Checkpoint KPP, Observation Towers, Border Guard Base (Застава)
        map.getBuildings().add(new BuildingFeature(
                "bld-kpp-1", "КПП «Північ»",
                gw * cs * 0.53, gh * cs * 0.26, 26, 16, 6.0, 0, "CHECKPOINT", 0.65
        ));
        map.getBuildings().add(new BuildingFeature(
                "bld-tower-west", "Спостережна вежа №1",
                gw * cs * 0.24, gh * cs * 0.28, 8, 8, 22.0, 0, "TOWER", 0.5
        ));
        map.getBuildings().add(new BuildingFeature(
                "bld-tower-east", "Спостережна вежа №2",
                gw * cs * 0.78, gh * cs * 0.27, 8, 8, 22.0, 0, "TOWER", 0.5
        ));
        map.getBuildings().add(new BuildingFeature(
                "bld-zastava", "Комендатура / Застава",
                gw * cs * 0.45, gh * cs * 0.74, 34, 20, 9.0, 0, "WAREHOUSE", 0.7
        ));

        // Border sensor traps (фотопастки та сейсмодатчики на лісових стежках)
        map.getSensorTraps().add(new SensorTrapFeature("trap-1", "Фотопастка «Ліс-Захід»", "BLUE", gw * cs * 0.19, gh * cs * 0.25, 160, "CAMERA_TRAP"));
        map.getSensorTraps().add(new SensorTrapFeature("trap-2", "Сейсмодатчик «Брід»", "BLUE", gw * cs * 0.37, gh * cs * 0.26, 190, "SEISMIC"));
        map.getSensorTraps().add(new SensorTrapFeature("trap-3", "Фотопастка «Просіка-Схід»", "BLUE", gw * cs * 0.71, gh * cs * 0.24, 170, "CAMERA_TRAP"));
        map.getSensorTraps().add(new SensorTrapFeature("trap-4", "Сейсмодатчик «Околиця»", "BLUE", gw * cs * 0.85, gh * cs * 0.28, 180, "SEISMIC"));
    }

    private static void buildUrbanVillage(TerrainMap map, double[] elev, int[] surf, long seed) {
        int gw = map.getGridWidth();
        int gh = map.getGridHeight();
        double cs = map.getCellSizeM();
        for (int y = 0; y < gh; y++) {
            for (int x = 0; x < gw; x++) {
                double nx = (double) x / gw;
                double ny = (double) y / gh;
                elev[y * gw + x] = Math.round((130.0 + fbm(nx * 2.5, ny * 2.5, seed) * 20.0) * 10.0) / 10.0;
                surf[y * gw + x] = SurfaceType.OPEN.code;
            }
        }
        // Crossroad
        paintPolylineSurface(map, surf, List.of(new double[]{0, gh * cs * 0.5}, new double[]{gw * cs, gh * cs * 0.5}), cs * 1.2, SurfaceType.ROAD.code);
        paintPolylineSurface(map, surf, List.of(new double[]{gw * cs * 0.5, 0}, new double[]{gw * cs * 0.5, gh * cs}), cs * 1.2, SurfaceType.ROAD.code);
        addSmallVillage(map, surf, gw * cs * 0.5, gh * cs * 0.5, 28, seed);
    }

    private static void addSmallVillage(TerrainMap map, int[] surf, double cx, double cy, int count, long seed) {
        Random rnd = new Random(seed);
        int gw = map.getGridWidth();
        int gh = map.getGridHeight();
        double cs = map.getCellSizeM();
        for (int i = 0; i < count; i++) {
            double angle = rnd.nextDouble() * Math.PI * 2;
            double rad = 50 + rnd.nextDouble() * 340;
            double bx = TerrainMath.clamp(cx + Math.cos(angle) * rad, 80, (gw - 2) * cs);
            double by = TerrainMath.clamp(cy + Math.sin(angle) * rad, 80, (gh - 2) * cs);
            double w = 12 + rnd.nextDouble() * 14;
            double l = 10 + rnd.nextDouble() * 16;
            double h = 5 + rnd.nextDouble() * 8;
            String kind = i % 5 == 0 ? "WAREHOUSE" : "HOUSE";
            map.getBuildings().add(new BuildingFeature(
                    "bld-" + UUID.randomUUID().toString().substring(0, 6),
                    kind.equals("WAREHOUSE") ? "Ангар #" + (i + 1) : "Будівля #" + (i + 1),
                    bx, by, w, l, h, rnd.nextDouble() * 180, kind, 0.65
            ));
            int gx = (int) TerrainMath.clamp(Math.round(bx / cs), 0, gw - 1);
            int gy = (int) TerrainMath.clamp(Math.round(by / cs), 0, gh - 1);
            if (surf[gy * gw + gx] == SurfaceType.OPEN.code) {
                surf[gy * gw + gx] = SurfaceType.URBAN.code;
            }
        }
    }

    private static void paintRoadWithBridges(TerrainMap map, double[] elev, int[] surf, List<double[]> pts, double radiusM) {
        int gw = map.getGridWidth();
        int gh = map.getGridHeight();
        double cs = map.getCellSizeM();
        for (int i = 0; i < pts.size() - 1; i++) {
            double[] a = pts.get(i);
            double[] b = pts.get(i + 1);
            double dist = Math.hypot(b[0] - a[0], b[1] - a[1]);
            int steps = Math.max(2, (int) (dist / (cs * 0.4)));
            for (int s = 0; s <= steps; s++) {
                double t = (double) s / steps;
                double px = a[0] + (b[0] - a[0]) * t;
                double py = a[1] + (b[1] - a[1]) * t;
                int minX = (int) TerrainMath.clamp((px - radiusM) / cs, 0, gw - 1);
                int maxX = (int) TerrainMath.clamp((px + radiusM) / cs, 0, gw - 1);
                int minY = (int) TerrainMath.clamp((py - radiusM) / cs, 0, gh - 1);
                int maxY = (int) TerrainMath.clamp((py + radiusM) / cs, 0, gh - 1);
                for (int gy = minY; gy <= maxY; gy++) {
                    for (int gx = minX; gx <= maxX; gx++) {
                        if (Math.hypot(gx * cs - px, gy * cs - py) <= radiusM) {
                            int idx = gy * gw + gx;
                            if (surf[idx] == SurfaceType.WATER.code || surf[idx] == SurfaceType.BRIDGE.code) {
                                surf[idx] = SurfaceType.BRIDGE.code;
                                elev[idx] = Math.max(elev[idx], 88.0);
                            } else {
                                surf[idx] = SurfaceType.ROAD.code;
                            }
                        }
                    }
                }
            }
        }
    }

    private static void paintPolylineSurface(TerrainMap map, int[] surf, List<double[]> pts, double radiusM, int surfaceCode) {
        int gw = map.getGridWidth();
        int gh = map.getGridHeight();
        double cs = map.getCellSizeM();
        for (int i = 0; i < pts.size() - 1; i++) {
            double[] a = pts.get(i);
            double[] b = pts.get(i + 1);
            double dist = Math.hypot(b[0] - a[0], b[1] - a[1]);
            int steps = Math.max(2, (int) (dist / (cs * 0.4)));
            for (int s = 0; s <= steps; s++) {
                double t = (double) s / steps;
                double px = a[0] + (b[0] - a[0]) * t;
                double py = a[1] + (b[1] - a[1]) * t;
                int minX = (int) TerrainMath.clamp((px - radiusM) / cs, 0, gw - 1);
                int maxX = (int) TerrainMath.clamp((px + radiusM) / cs, 0, gw - 1);
                int minY = (int) TerrainMath.clamp((py - radiusM) / cs, 0, gh - 1);
                int maxY = (int) TerrainMath.clamp((py + radiusM) / cs, 0, gh - 1);
                for (int gy = minY; gy <= maxY; gy++) {
                    for (int gx = minX; gx <= maxX; gx++) {
                        if (Math.hypot(gx * cs - px, gy * cs - py) <= radiusM) {
                            int idx = gy * gw + gx;
                            if (surf[idx] != SurfaceType.WATER.code && surf[idx] != SurfaceType.BRIDGE.code) {
                                surf[idx] = surfaceCode;
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Imports real-world map data: ESRI ASCII DEM (.asc) or normalized heightGrid + OSM/QGIS GeoJSON + optional raster overlay.
     */
    public static TerrainMap importFromGeoData(GeoImportRequest req, ObjectMapper mapper) {
        int gw = Math.max(32, Math.min(200, req.gridWidth() > 0 ? req.gridWidth() : 100));
        int gh = Math.max(32, Math.min(200, req.gridHeight() > 0 ? req.gridHeight() : 100));
        double cs = Math.max(10.0, Math.min(250.0, req.cellSizeM() > 0 ? req.cellSizeM() : 40.0));

        TerrainMap map = new TerrainMap();
        map.setId("map-" + UUID.randomUUID().toString().substring(0, 8));
        map.setName(req.name() != null && !req.name().isBlank() ? req.name() : "Імпортована реальна карта");
        map.setDescription(req.description() != null ? req.description() : "Імпортовано з GeoJSON / DEM");
        map.setRegionType("IMPORTED_REAL");
        map.setGridWidth(gw);
        map.setGridHeight(gh);
        map.setCellSizeM(cs);
        map.setOriginLat(req.originLat() != 0 ? req.originLat() : 50.45);
        map.setOriginLon(req.originLon() != 0 ? req.originLon() : 30.52);
        map.setOverlayImageDataUrl(req.overlayImageDataUrl());
        map.setOverlayOpacity(req.overlayOpacity() > 0 ? req.overlayOpacity() : 0.65);

        double[] elev = new double[gw * gh];
        int[] surf = new int[gw * gh];
        Arrays.fill(elev, req.minElevationM() > 0 ? req.minElevationM() : 100.0);
        Arrays.fill(surf, SurfaceType.OPEN.code);

        // 1. Parse ESRI ASCII Grid (.asc) if provided
        if (req.asciiDem() != null && !req.asciiDem().isBlank()) {
            parseAsciiDem(req.asciiDem(), elev, gw, gh);
        } else if (req.heightGrid() != null && req.heightGrid().length == gw * gh) {
            double minE = req.minElevationM();
            double maxE = req.maxElevationM() > minE ? req.maxElevationM() : minE + 100.0;
            for (int i = 0; i < elev.length; i++) {
                double v = req.heightGrid()[i];
                elev[i] = (v >= 0.0 && v <= 1.0) ? (minE + v * (maxE - minE)) : v;
            }
        }

        // 2. Parse GeoJSON (roads, forests, rivers, buildings, kss)
        if (req.geoJson() != null && !req.geoJson().isBlank()) {
            parseGeoJson(req.geoJson(), map, surf, mapper);
        }

        map.setElevations(elev);
        map.setSurfaces(surf);
        return map;
    }

    private static void parseAsciiDem(String ascii, double[] outElev, int outW, int outH) {
        String[] lines = ascii.trim().split("\\r?\\n");
        int ncols = 0, nrows = 0;
        double nodata = -9999;
        List<Double> values = new ArrayList<>();

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String lower = trimmed.toLowerCase();
            if (lower.startsWith("ncols")) ncols = Integer.parseInt(trimmed.split("\\s+")[1]);
            else if (lower.startsWith("nrows")) nrows = Integer.parseInt(trimmed.split("\\s+")[1]);
            else if (lower.startsWith("nodata_value")) nodata = Double.parseDouble(trimmed.split("\\s+")[1]);
            else if (lower.startsWith("xll") || lower.startsWith("yll") || lower.startsWith("cellsize")) continue;
            else {
                for (String tok : trimmed.split("\\s+")) {
                    try {
                        double val = Double.parseDouble(tok);
                        values.add(Math.abs(val - nodata) < 0.01 ? 100.0 : val);
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        if (ncols > 1 && nrows > 1 && values.size() >= ncols * nrows) {
            for (int y = 0; y < outH; y++) {
                int sy = Math.min(nrows - 1, (int) ((double) y / outH * nrows));
                for (int x = 0; x < outW; x++) {
                    int sx = Math.min(ncols - 1, (int) ((double) x / outW * ncols));
                    outElev[y * outW + x] = values.get(sy * ncols + sx);
                }
            }
        }
    }

    private static void parseGeoJson(String geoJsonText, TerrainMap map, int[] surf, ObjectMapper mapper) {
        try {
            JsonNode root = mapper.readTree(geoJsonText);
            JsonNode features = root.path("features");
            if (!features.isArray()) return;

            double minLon = Double.POSITIVE_INFINITY, maxLon = Double.NEGATIVE_INFINITY;
            double minLat = Double.POSITIVE_INFINITY, maxLat = Double.NEGATIVE_INFINITY;

            // Compute bbox if geographic coordinates (lon/lat)
            List<double[]> allCoords = new ArrayList<>();
            collectCoords(features, allCoords);
            for (double[] c : allCoords) {
                minLon = Math.min(minLon, c[0]);
                maxLon = Math.max(maxLon, c[0]);
                minLat = Math.min(minLat, c[1]);
                maxLat = Math.max(maxLat, c[1]);
            }
            if (allCoords.isEmpty()) return;

            boolean isLatLon = Math.abs(minLon) <= 180 && Math.abs(maxLon) <= 180 && Math.abs(minLat) <= 90 && Math.abs(maxLat) <= 90;
            double spanX = Math.max(1e-6, maxLon - minLon);
            double spanY = Math.max(1e-6, maxLat - minLat);
            double mapW = map.getWidthM();
            double mapH = map.getHeightM();
            if (isLatLon) {
                map.setOriginLat(maxLat);
                map.setOriginLon(minLon);
            }

            for (JsonNode feat : features) {
                JsonNode props = feat.path("properties");
                JsonNode geom = feat.path("geometry");
                String gType = geom.path("type").asText("");
                JsonNode coords = geom.path("coordinates");

                String kind = detectFeatureKind(props);
                if ("LineString".equals(gType)) {
                    List<double[]> pts = toWorldPoints(coords, isLatLon, minLon, maxLat, spanX, spanY, mapW, mapH);
                    int sCode = switch (kind) {
                        case "WATER" -> SurfaceType.WATER.code;
                        case "KSS" -> SurfaceType.KSS.code;
                        case "TRENCH" -> SurfaceType.TRENCH.code;
                        default -> SurfaceType.ROAD.code;
                    };
                    paintPolylineSurface(map, surf, pts, map.getCellSizeM() * 0.9, sCode);
                } else if ("Polygon".equals(gType) && coords.isArray() && !coords.isEmpty()) {
                    List<double[]> ring = toWorldPoints(coords.get(0), isLatLon, minLon, maxLat, spanX, spanY, mapW, mapH);
                    if ("BUILDING".equals(kind)) {
                        addBuildingFromRing(map, ring, props);
                    } else {
                        int sCode = switch (kind) {
                            case "FOREST" -> SurfaceType.FOREST.code;
                            case "WATER" -> SurfaceType.WATER.code;
                            case "SWAMP" -> SurfaceType.SWAMP.code;
                            case "MINEFIELD" -> SurfaceType.MINEFIELD.code;
                            case "URBAN" -> SurfaceType.URBAN.code;
                            default -> SurfaceType.FOREST.code;
                        };
                        rasterizePolygon(map, surf, ring, sCode);
                    }
                }
            }
        } catch (Exception ignored) {
            // Keep terrain usable even if malformed GeoJSON snippet
        }
    }

    private static void collectCoords(JsonNode node, List<double[]> out) {
        if (node == null || node.isMissingNode()) return;
        if (node.isArray() && node.size() >= 2 && node.get(0).isNumber() && node.get(1).isNumber()) {
            out.add(new double[]{node.get(0).asDouble(), node.get(1).asDouble()});
        } else if (node.isArray()) {
            for (JsonNode child : node) collectCoords(child, out);
        } else if (node.isObject()) {
            if (node.has("coordinates")) collectCoords(node.get("coordinates"), out);
            if (node.has("geometry")) collectCoords(node.get("geometry"), out);
            if (node.has("features")) collectCoords(node.get("features"), out);
        }
    }

    private static List<double[]> toWorldPoints(JsonNode arr, boolean isLatLon, double minLon, double maxLat, double spanX, double spanY, double mapW, double mapH) {
        List<double[]> pts = new ArrayList<>();
        if (arr == null || !arr.isArray()) return pts;
        for (JsonNode p : arr) {
            if (p.isArray() && p.size() >= 2) {
                double rx = p.get(0).asDouble();
                double ry = p.get(1).asDouble();
                double wx = isLatLon ? ((rx - minLon) / spanX) * mapW : TerrainMath.clamp(rx, 0, mapW);
                double wy = isLatLon ? ((maxLat - ry) / spanY) * mapH : TerrainMath.clamp(ry, 0, mapH);
                pts.add(new double[]{wx, wy});
            }
        }
        return pts;
    }

    private static String detectFeatureKind(JsonNode props) {
        if (props == null || props.isMissingNode()) return "FOREST";
        if (props.has("building") || "building".equalsIgnoreCase(props.path("type").asText())) return "BUILDING";
        if (props.has("highway") || "road".equalsIgnoreCase(props.path("type").asText())) return "ROAD";
        if (props.has("waterway") || "water".equalsIgnoreCase(props.path("natural").asText()) || "water".equalsIgnoreCase(props.path("type").asText())) return "WATER";
        if ("forest".equalsIgnoreCase(props.path("landuse").asText()) || "wood".equalsIgnoreCase(props.path("natural").asText()) || "forest".equalsIgnoreCase(props.path("type").asText())) return "FOREST";
        if ("wetland".equalsIgnoreCase(props.path("natural").asText()) || "swamp".equalsIgnoreCase(props.path("type").asText())) return "SWAMP";
        if ("kss".equalsIgnoreCase(props.path("type").asText()) || "border".equalsIgnoreCase(props.path("type").asText())) return "KSS";
        if ("trench".equalsIgnoreCase(props.path("type").asText())) return "TRENCH";
        if ("minefield".equalsIgnoreCase(props.path("type").asText())) return "MINEFIELD";
        return "FOREST";
    }

    private static void addBuildingFromRing(TerrainMap map, List<double[]> ring, JsonNode props) {
        if (ring.size() < 3) return;
        double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        for (double[] p : ring) {
            minX = Math.min(minX, p[0]); maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]);
        }
        double cx = (minX + maxX) * 0.5;
        double cy = (minY + maxY) * 0.5;
        double w = Math.max(8, Math.min(120, maxX - minX));
        double l = Math.max(8, Math.min(120, maxY - minY));
        double h = props.path("height").asDouble(8.0);
        String name = props.path("name").asText("Будівля");
        map.getBuildings().add(new BuildingFeature(
                "bld-" + UUID.randomUUID().toString().substring(0, 6), name, cx, cy, w, l, h, 0, "HOUSE", 0.65
        ));
    }

    private static void rasterizePolygon(TerrainMap map, int[] surf, List<double[]> poly, int surfaceCode) {
        if (poly.size() < 3) return;
        int gw = map.getGridWidth();
        int gh = map.getGridHeight();
        double cs = map.getCellSizeM();
        for (int gy = 0; gy < gh; gy++) {
            double py = gy * cs;
            for (int gx = 0; gx < gw; gx++) {
                double px = gx * cs;
                if (pointInPolygon(px, py, poly)) {
                    surf[gy * gw + gx] = surfaceCode;
                }
            }
        }
    }

    private static boolean pointInPolygon(double x, double y, List<double[]> poly) {
        boolean inside = false;
        for (int i = 0, j = poly.size() - 1; i < poly.size(); j = i++) {
            double xi = poly.get(i)[0], yi = poly.get(i)[1];
            double xj = poly.get(j)[0], yj = poly.get(j)[1];
            boolean intersect = ((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / ((yj - yi) + 1e-9) + xi);
            if (intersect) inside = !inside;
        }
        return inside;
    }

    // Smooth fractal Brownian motion (deterministic value noise)
    private static double fbm(double x, double y, long seed) {
        double sum = 0.0;
        double amp = 0.5;
        double freq = 1.0;
        for (int i = 0; i < 4; i++) {
            sum += amp * valueNoise(x * freq, y * freq, seed + i * 1013L);
            freq *= 2.05;
            amp *= 0.5;
        }
        return sum;
    }

    private static double valueNoise(double x, double y, long seed) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        double xf = x - xi;
        double yf = y - yi;
        double u = xf * xf * (3 - 2 * xf);
        double v = yf * yf * (3 - 2 * yf);

        double n00 = hash2d(xi, yi, seed);
        double n10 = hash2d(xi + 1, yi, seed);
        double n01 = hash2d(xi, yi + 1, seed);
        double n11 = hash2d(xi + 1, yi + 1, seed);

        double x1 = n00 * (1 - u) + n10 * u;
        double x2 = n01 * (1 - u) + n11 * u;
        return x1 * (1 - v) + x2 * v;
    }

    private static double hash2d(int x, int y, long seed) {
        long h = seed ^ (x * 374761393L) ^ (y * 668265263L);
        h = (h ^ (h >> 13)) * 1274126177L;
        h ^= (h >> 16);
        return ((h & 0xFFFFFFL) / (double) 0xFFFFFFL);
    }
}
