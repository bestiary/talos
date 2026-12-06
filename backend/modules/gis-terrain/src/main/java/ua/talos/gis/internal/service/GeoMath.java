package ua.talos.gis.internal.service;

import ua.talos.gis.api.MapScalePreset;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Geodetic, projection, Slippy-map, Terrarium RGB-DEM, and 2D computational geometry helpers.
 */
public final class GeoMath {

    public static final double EARTH_RADIUS_M = 6_371_008.8;
    /**
     * Standard 4/3 Earth refraction radius for optical/radio horizon and LOS calculations.
     */
    public static final double EFFECTIVE_EARTH_RADIUS_M = EARTH_RADIUS_M * 4.0 / 3.0;
    public static final double SPEED_OF_LIGHT_MS = 299_792_458.0;

    private GeoMath() {
    }

    public static double haversineDistanceM(double lon1, double lat1, double lon2, double lat2) {
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);
        double dLat = rLat2 - rLat1;
        double dLon = Math.toRadians(lon2 - lon1);
        double sinLat = Math.sin(dLat * 0.5);
        double sinLon = Math.sin(dLon * 0.5);
        double a = sinLat * sinLat + Math.cos(rLat1) * Math.cos(rLat2) * sinLon * sinLon;
        double c = 2.0 * Math.atan2(Math.sqrt(Math.max(0.0, a)), Math.sqrt(Math.max(0.0, 1.0 - a)));
        return EARTH_RADIUS_M * c;
    }

    public static double metersPerDegreeLat(double latDeg) {
        double rad = Math.toRadians(latDeg);
        return 111_132.92 - 559.82 * Math.cos(2.0 * rad) + 1.175 * Math.cos(4.0 * rad);
    }

    public static double metersPerDegreeLon(double latDeg) {
        double cosLat = Math.max(0.01, Math.cos(Math.toRadians(latDeg)));
        return 111_319.49 * cosLat;
    }

    public static int computeUtmSrid(double centerLon, double centerLat) {
        int zone = (int) Math.floor((centerLon + 180.0) / 6.0) + 1;
        zone = Math.max(1, Math.min(60, zone));
        return (centerLat >= 0.0 ? 32600 : 32700) + zone;
    }

    public static MapScalePreset inferScalePreset(double widthM, double heightM) {
        double maxSide = Math.max(widthM, heightM);
        if (maxSide <= 3_500.0) {
            return MapScalePreset.MICRO_TACTICAL;
        }
        if (maxSide <= 40_000.0) {
            return MapScalePreset.TACTICAL;
        }
        return MapScalePreset.OPERATIONAL;
    }

    /**
     * Decodes Mapzen / AWS Terrarium RGB elevation in meters:
     * {@code h = (R * 256 + G + B / 256.0) - 32768.0}
     */
    public static double decodeTerrariumRgb(int r, int g, int b) {
        return (r * 256.0 + g + b / 256.0) - 32768.0;
    }

    public static double decodeTerrariumArgb(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return decodeTerrariumRgb(r, g, b);
    }

    public static int encodeTerrariumRgb(double elevationM) {
        double shifted = Math.max(0.0, Math.min(65535.996, elevationM + 32768.0));
        int r = (int) Math.floor(shifted / 256.0);
        double rem = shifted - r * 256.0;
        int g = (int) Math.floor(rem);
        int b = (int) Math.round((rem - g) * 256.0);
        if (b >= 256) {
            b = 0;
            g++;
            if (g >= 256) {
                g = 0;
                r = Math.min(255, r + 1);
            }
        }
        return (0xFF << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public static double lonToTileXDouble(double lon, int zoom) {
        double n = Math.pow(2.0, zoom);
        return ((lon + 180.0) / 360.0) * n;
    }

    public static double latToTileYDouble(double lat, int zoom) {
        double clamped = Math.max(-85.05112878, Math.min(85.05112878, lat));
        double latRad = Math.toRadians(clamped);
        double n = Math.pow(2.0, zoom);
        return (1.0 - Math.log(Math.tan(latRad) + 1.0 / Math.cos(latRad)) / Math.PI) * 0.5 * n;
    }

    public static int lonToTileX(double lon, int zoom) {
        int maxTile = (1 << zoom) - 1;
        return Math.max(0, Math.min(maxTile, (int) Math.floor(lonToTileXDouble(lon, zoom))));
    }

    public static int latToTileY(double lat, int zoom) {
        int maxTile = (1 << zoom) - 1;
        return Math.max(0, Math.min(maxTile, (int) Math.floor(latToTileYDouble(lat, zoom))));
    }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * Computes horizontal distance in meters from point (px, py) to segment (ax, ay)-(bx, by)
     * using local equirectangular scaling around the segment midpoint.
     */
    public static double pointToSegmentDistanceM(
            double pLon, double pLat,
            double aLon, double aLat,
            double bLon, double bLat
    ) {
        double refLat = 0.5 * (aLat + bLat);
        double mLon = metersPerDegreeLon(refLat);
        double mLat = metersPerDegreeLat(refLat);

        double px = (pLon - aLon) * mLon;
        double py = (pLat - aLat) * mLat;
        double bx = (bLon - aLon) * mLon;
        double by = (bLat - aLat) * mLat;

        double lenSq = bx * bx + by * by;
        if (lenSq < 1e-9) {
            return Math.hypot(px, py);
        }
        double t = clamp((px * bx + py * by) / lenSq, 0.0, 1.0);
        double projX = t * bx;
        double projY = t * by;
        return Math.hypot(px - projX, py - projY);
    }

    /**
     * Standard ray-casting point-in-polygon check with closed-boundary inclusion
     * (matching PostGIS ST_Intersects semantics) for a linear ring [[lon, lat], ...].
     */
    public static boolean pointInRing(double lon, double lat, List<double[]> ring) {
        if (ring == null || ring.size() < 3) {
            return false;
        }
        boolean inside = false;
        int n = ring.size();
        for (int i = 0, j = n - 1; i < n; j = i++) {
            double xi = ring.get(i)[0], yi = ring.get(i)[1];
            double xj = ring.get(j)[0], yj = ring.get(j)[1];
            if (isPointOnSegment(lon, lat, xi, yi, xj, yj, 1e-9)) {
                return true;
            }
            boolean intersect = ((yi > lat) != (yj > lat))
                    && (lon < (xj - xi) * (lat - yi) / ((yj - yi) + 1e-18) + xi);
            if (intersect) {
                inside = !inside;
            }
        }
        return inside;
    }

    private static boolean isPointOnSegment(
            double px, double py, double ax, double ay, double bx, double by, double eps
    ) {
        if (px < Math.min(ax, bx) - eps || px > Math.max(ax, bx) + eps
                || py < Math.min(ay, by) - eps || py > Math.max(ay, by) + eps) {
            return false;
        }
        double dx = bx - ax;
        double dy = by - ay;
        double len = Math.hypot(dx, dy);
        if (len < eps) {
            return Math.hypot(px - ax, py - ay) <= eps;
        }
        double cross = Math.abs((px - ax) * dy - (py - ay) * dx);
        return cross <= eps * len;
    }

    /**
     * Extracts raw GeoJSON Geometry map from either a Geometry object or a Feature wrapper.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> extractGeometryMap(Map<String, Object> geojson) {
        if (geojson == null) {
            return null;
        }
        Object type = geojson.get("type");
        if ("Feature".equals(type) && geojson.get("geometry") instanceof Map<?, ?> geomMap) {
            return new LinkedHashMap<>((Map<String, Object>) geomMap);
        }
        if (type instanceof String s && (
                "Point".equals(s) || "MultiPoint".equals(s)
                        || "LineString".equals(s) || "MultiLineString".equals(s)
                        || "Polygon".equals(s) || "MultiPolygon".equals(s)
                        || "GeometryCollection".equals(s)
        )) {
            return new LinkedHashMap<>(geojson);
        }
        return null;
    }

    /**
     * Parsed lightweight geometry for fast in-memory point containment and polyline proximity tests
     * during LOS, Viewshed, and A* pathfinding rasterization.
     */
    public record ParsedGeometry(
            String type,
            double minLon,
            double minLat,
            double maxLon,
            double maxLat,
            List<List<double[]>> polygonRings,
            List<List<double[]>> lineStrings,
            List<double[]> points
    ) {
        public boolean bboxContains(double lon, double lat, double padDeg) {
            return lon >= (minLon - padDeg) && lon <= (maxLon + padDeg)
                    && lat >= (minLat - padDeg) && lat <= (maxLat + padDeg);
        }

        public boolean containsOrNear(double lon, double lat, double lineHalfWidthM) {
            double padDeg = lineHalfWidthM / 111_000.0 + 1e-5;
            if (!bboxContains(lon, lat, padDeg)) {
                return false;
            }
            for (List<double[]> ring : polygonRings) {
                if (pointInRing(lon, lat, ring)) {
                    return true;
                }
            }
            for (List<double[]> line : lineStrings) {
                for (int i = 0; i < line.size() - 1; i++) {
                    double[] a = line.get(i);
                    double[] b = line.get(i + 1);
                    if (pointToSegmentDistanceM(lon, lat, a[0], a[1], b[0], b[1]) <= lineHalfWidthM) {
                        return true;
                    }
                }
            }
            for (double[] pt : points) {
                if (haversineDistanceM(lon, lat, pt[0], pt[1]) <= lineHalfWidthM) {
                    return true;
                }
            }
            return false;
        }
    }

    public static ParsedGeometry parseGeoJsonGeometry(Map<String, Object> raw) {
        Map<String, Object> geom = extractGeometryMap(raw);
        if (geom == null) {
            return new ParsedGeometry("NONE", 0, 0, 0, 0, List.of(), List.of(), List.of());
        }
        String type = String.valueOf(geom.get("type"));
        Object coordsObj = geom.get("coordinates");
        List<List<double[]>> rings = new ArrayList<>();
        List<List<double[]>> lines = new ArrayList<>();
        List<double[]> points = new ArrayList<>();
        double[] bounds = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};

        switch (type) {
            case "Point" -> {
                double[] pt = toPoint(coordsObj);
                if (pt != null) {
                    points.add(pt);
                    expandBounds(bounds, pt);
                }
            }
            case "LineString" -> {
                List<double[]> line = toPointList(coordsObj, bounds);
                if (line.size() >= 2) {
                    lines.add(line);
                }
            }
            case "MultiLineString" -> {
                if (coordsObj instanceof List<?> list) {
                    for (Object item : list) {
                        List<double[]> line = toPointList(item, bounds);
                        if (line.size() >= 2) {
                            lines.add(line);
                        }
                    }
                }
            }
            case "Polygon" -> {
                if (coordsObj instanceof List<?> ringList && !ringList.isEmpty()) {
                    // Exterior ring
                    List<double[]> ext = toPointList(ringList.get(0), bounds);
                    if (ext.size() >= 3) {
                        rings.add(ext);
                    }
                }
            }
            case "MultiPolygon" -> {
                if (coordsObj instanceof List<?> polyList) {
                    for (Object polyObj : polyList) {
                        if (polyObj instanceof List<?> ringList && !ringList.isEmpty()) {
                            List<double[]> ext = toPointList(ringList.get(0), bounds);
                            if (ext.size() >= 3) {
                                rings.add(ext);
                            }
                        }
                    }
                }
            }
            default -> {
                // Ignore unsupported geometry collections for fast raster
            }
        }

        if (!Double.isFinite(bounds[0])) {
            return new ParsedGeometry(type, 0, 0, 0, 0, List.of(), List.of(), List.of());
        }
        return new ParsedGeometry(type, bounds[0], bounds[1], bounds[2], bounds[3], rings, lines, points);
    }

    private static List<double[]> toPointList(Object obj, double[] bounds) {
        List<double[]> out = new ArrayList<>();
        if (obj instanceof List<?> list) {
            for (Object elem : list) {
                double[] pt = toPoint(elem);
                if (pt != null) {
                    out.add(pt);
                    expandBounds(bounds, pt);
                }
            }
        }
        return out;
    }

    private static double[] toPoint(Object obj) {
        if (obj instanceof List<?> list && list.size() >= 2
                && list.get(0) instanceof Number n0
                && list.get(1) instanceof Number n1) {
            return new double[]{n0.doubleValue(), n1.doubleValue()};
        }
        return null;
    }

    private static void expandBounds(double[] bounds, double[] pt) {
        bounds[0] = Math.min(bounds[0], pt[0]);
        bounds[1] = Math.min(bounds[1], pt[1]);
        bounds[2] = Math.max(bounds[2], pt[0]);
        bounds[3] = Math.max(bounds[3], pt[1]);
    }
}
