package ua.talos.terrain;

import ua.talos.catalog.model.MobilityDomain;
import ua.talos.catalog.model.MobilityProfile;
import ua.talos.terrain.model.*;

import java.util.*;

public final class TerrainMath {

    private TerrainMath() {}

    public static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    public static double getElevation(TerrainMap map, double x, double y) {
        if (map == null || map.getElevations() == null || map.getElevations().length == 0) return 0.0;
        int w = map.getGridWidth();
        int h = map.getGridHeight();
        double cs = map.getCellSizeM();
        double gx = clamp(x / cs, 0, w - 1.0001);
        double gy = clamp(y / cs, 0, h - 1.0001);

        int x0 = (int) Math.floor(gx);
        int y0 = (int) Math.floor(gy);
        int x1 = Math.min(x0 + 1, w - 1);
        int y1 = Math.min(y0 + 1, h - 1);

        double tx = gx - x0;
        double ty = gy - y0;

        double[] el = map.getElevations();
        double v00 = el[y0 * w + x0];
        double v10 = el[y0 * w + x1];
        double v01 = el[y1 * w + x0];
        double v11 = el[y1 * w + x1];

        double top = v00 * (1 - tx) + v10 * tx;
        double bot = v01 * (1 - tx) + v11 * tx;
        return top * (1 - ty) + bot * ty;
    }

    public static SurfaceType getSurface(TerrainMap map, double x, double y) {
        if (map == null || map.getSurfaces() == null || map.getSurfaces().length == 0) return SurfaceType.OPEN;
        int w = map.getGridWidth();
        int h = map.getGridHeight();
        double cs = map.getCellSizeM();
        int gx = (int) clamp(Math.round(x / cs), 0, w - 1);
        int gy = (int) clamp(Math.round(y / cs), 0, h - 1);
        return SurfaceType.fromCode(map.getSurfaces()[gy * w + gx]);
    }

    public static double getSlopeDeg(TerrainMap map, double x, double y) {
        double d = Math.max(5.0, map.getCellSizeM() * 0.5);
        double dzdx = (getElevation(map, x + d, y) - getElevation(map, x - d, y)) / (2.0 * d);
        double dzdy = (getElevation(map, x, y + d) - getElevation(map, x, y - d)) / (2.0 * d);
        double grad = Math.hypot(dzdx, dzdy);
        return Math.toDegrees(Math.atan(grad));
    }

    public static boolean isPointInBuilding(BuildingFeature b, double px, double py) {
        if (!b.isIntact()) return false;
        double dx = px - b.getX();
        double dy = py - b.getY();
        double rad = Math.toRadians(-b.getRotationDeg());
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double lx = dx * cos - dy * sin;
        double ly = dx * sin + dy * cos;
        return Math.abs(lx) <= b.getWidthM() * 0.5 && Math.abs(ly) <= b.getLengthM() * 0.5;
    }

    public static BuildingFeature getBuildingAt(TerrainMap map, double x, double y) {
        if (map.getBuildings() == null) return null;
        for (BuildingFeature b : map.getBuildings()) {
            if (isPointInBuilding(b, x, y)) {
                return b;
            }
        }
        return null;
    }

    public static LosResult checkLineOfSight(
            TerrainMap map,
            double x1, double y1, double eyeHeight1,
            double x2, double y2, double eyeHeight2
    ) {
        double dist = Math.hypot(x2 - x1, y2 - y1);
        if (dist < 1.0) {
            return new LosResult(true, dist, 0.0, 0, 0, "");
        }

        double z1 = getElevation(map, x1, y1) + eyeHeight1;
        double z2 = getElevation(map, x2, y2) + eyeHeight2;

        double stepM = Math.max(8.0, Math.min(20.0, map.getCellSizeM() * 0.45));
        int steps = Math.max(2, (int) Math.ceil(dist / stepM));
        double foliageM = 0.0;
        double actualStep = dist / steps;

        // Pre-filter candidate buildings along bounding box for speed
        double minX = Math.min(x1, x2) - 40;
        double maxX = Math.max(x1, x2) + 40;
        double minY = Math.min(y1, y2) - 40;
        double maxY = Math.max(y1, y2) + 40;
        List<BuildingFeature> nearbyBuildings = null;
        if (map.getBuildings() != null && !map.getBuildings().isEmpty()) {
            for (BuildingFeature b : map.getBuildings()) {
                if (b.isIntact() && b.getX() >= minX && b.getX() <= maxX && b.getY() >= minY && b.getY() <= maxY) {
                    if (nearbyBuildings == null) nearbyBuildings = new ArrayList<>();
                    nearbyBuildings.add(b);
                }
            }
        }

        for (int i = 1; i < steps; i++) {
            double t = (double) i / steps;
            double px = x1 + (x2 - x1) * t;
            double py = y1 + (y2 - y1) * t;
            double rayZ = z1 + (z2 - z1) * t;

            double groundZ = getElevation(map, px, py);
            if (rayZ < groundZ + 0.15) {
                return new LosResult(false, dist, foliageM, px, py, "TERRAIN");
            }

            if (nearbyBuildings != null) {
                for (BuildingFeature b : nearbyBuildings) {
                    if (isPointInBuilding(b, px, py)) {
                        // Exclude start/end if observer or target is inside the building
                        double dStart = Math.hypot(px - x1, py - y1);
                        double dEnd = Math.hypot(px - x2, py - y2);
                        if (dStart > 12.0 && dEnd > 12.0 && rayZ < groundZ + b.getHeightM()) {
                            return new LosResult(false, dist, foliageM, px, py, "BUILDING");
                        }
                    }
                }
            }

            // Tree canopy height (~14m in forest)
            SurfaceType surf = getSurface(map, px, py);
            if (surf == SurfaceType.FOREST && rayZ < groundZ + 14.0) {
                foliageM += actualStep;
                if (foliageM > 140.0) {
                    return new LosResult(false, dist, foliageM, px, py, "FOREST");
                }
            }
        }

        return new LosResult(true, dist, foliageM, 0, 0, "");
    }

    public static ViewshedResult computeViewshed(
            TerrainMap map,
            double originX,
            double originY,
            double observerHeightM,
            double maxRangeM,
            double targetHeightM
    ) {
        double range = clamp(maxRangeM, 100.0, 4000.0);
        int samples = 64;
        double minX = clamp(originX - range, 0, map.getWidthM());
        double maxX = clamp(originX + range, 0, map.getWidthM());
        double minY = clamp(originY - range, 0, map.getHeightM());
        double maxY = clamp(originY + range, 0, map.getHeightM());

        double stepM = Math.max(map.getCellSizeM() * 0.75, (2.0 * range) / samples);
        int gw = Math.max(1, (int) Math.ceil((maxX - minX) / stepM));
        int gh = Math.max(1, (int) Math.ceil((maxY - minY) / stepM));
        int[] vis = new int[gw * gh];

        for (int gy = 0; gy < gh; gy++) {
            double py = minY + (gy + 0.5) * stepM;
            for (int gx = 0; gx < gw; gx++) {
                double px = minX + (gx + 0.5) * stepM;
                double d = Math.hypot(px - originX, py - originY);
                if (d > range) {
                    vis[gy * gw + gx] = 0;
                    continue;
                }
                LosResult los = checkLineOfSight(map, originX, originY, observerHeightM, px, py, targetHeightM);
                if (!los.visible()) {
                    vis[gy * gw + gx] = 0;
                } else if (los.foliageAccumulatedM() > 25.0) {
                    vis[gy * gw + gx] = 1;
                } else {
                    vis[gy * gw + gx] = 2;
                }
            }
        }

        return new ViewshedResult(originX, originY, observerHeightM, range, gw, gh, minX, minY, stepM, vis);
    }

    public static List<double[]> findPath(
            TerrainMap map,
            double startX, double startY,
            double goalX, double goalY,
            MobilityProfile mobility
    ) {
        List<double[]> direct = List.of(new double[]{goalX, goalY});
        if (mobility == null || mobility.domain() == MobilityDomain.AIR_ROTARY || mobility.domain() == MobilityDomain.AIR_FIXED) {
            return direct;
        }
        if (mobility.domain() == MobilityDomain.STATIONARY) {
            return List.of();
        }

        int w = map.getGridWidth();
        int h = map.getGridHeight();
        double cs = map.getCellSizeM();
        int sx = (int) clamp(Math.round(startX / cs), 0, w - 1);
        int sy = (int) clamp(Math.round(startY / cs), 0, h - 1);
        int gx = (int) clamp(Math.round(goalX / cs), 0, w - 1);
        int gy = (int) clamp(Math.round(goalY / cs), 0, h - 1);

        if (sx == gx && sy == gy) return direct;

        int total = w * h;
        double[] gScore = new double[total];
        Arrays.fill(gScore, Double.POSITIVE_INFINITY);
        int[] cameFrom = new int[total];
        Arrays.fill(cameFrom, -1);
        boolean[] closed = new boolean[total];

        int startIdx = sy * w + sx;
        int goalIdx = gy * w + gx;
        gScore[startIdx] = 0.0;

        PriorityQueue<double[]> open = new PriorityQueue<>(Comparator.comparingDouble(a -> a[1]));
        open.add(new double[]{startIdx, Math.hypot(gx - sx, gy - sy)});

        int[][] dirs = {
                {1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
        };

        int maxIter = Math.min(total * 2, 12000);
        int iter = 0;
        int bestIdx = startIdx;
        double bestH = Math.hypot(gx - sx, gy - sy);

        while (!open.isEmpty() && iter++ < maxIter) {
            int curr = (int) open.poll()[0];
            if (closed[curr]) continue;
            closed[curr] = true;

            int cx = curr % w;
            int cy = curr / w;
            double ch = Math.hypot(gx - cx, gy - cy);
            if (ch < bestH) {
                bestH = ch;
                bestIdx = curr;
            }
            if (curr == goalIdx) {
                bestIdx = curr;
                break;
            }

            double cElev = map.getElevations()[curr];
            for (int[] dir : dirs) {
                int nx = cx + dir[0];
                int ny = cy + dir[1];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                int nIdx = ny * w + nx;
                if (closed[nIdx]) continue;

                SurfaceType surf = SurfaceType.fromCode(map.getSurfaces()[nIdx]);
                double stepDist = (dir[0] != 0 && dir[1] != 0) ? 1.4142 : 1.0;

                if (surf == SurfaceType.WATER && !mobility.amphibious()) {
                    continue;
                }

                double nElev = map.getElevations()[nIdx];
                double slopeDeg = Math.toDegrees(Math.atan2(Math.abs(nElev - cElev), stepDist * cs));
                if (slopeDeg > mobility.slopeLimitDeg()) {
                    continue;
                }

                double costMult = switch (surf) {
                    case ROAD, BRIDGE -> 0.65;
                    case OPEN, URBAN, KSS -> 1.0;
                    case TRENCH -> mobility.domain() == MobilityDomain.FOOT ? 0.9 : 2.2;
                    case FOREST -> mobility.domain() == MobilityDomain.FOOT ? 1.15 : (1.0 / Math.max(0.2, mobility.forestFactor()));
                    case SWAMP -> mobility.domain() == MobilityDomain.FOOT ? 2.0 : 4.5;
                    case WATER -> 3.0; // amphibious
                    case MINEFIELD -> 3.5; // prefer avoiding if possible
                };
                costMult += (slopeDeg / 45.0) * 0.8;

                double tentativeG = gScore[curr] + stepDist * costMult;
                if (tentativeG < gScore[nIdx]) {
                    cameFrom[nIdx] = curr;
                    gScore[nIdx] = tentativeG;
                    double f = tentativeG + Math.hypot(gx - nx, gy - ny) * 0.7;
                    open.add(new double[]{nIdx, f});
                }
            }
        }

        if (bestIdx == startIdx) {
            return direct;
        }

        LinkedList<double[]> path = new LinkedList<>();
        int curr = bestIdx;
        while (curr != -1 && curr != startIdx) {
            int px = curr % w;
            int py = curr / w;
            path.addFirst(new double[]{px * cs, py * cs});
            curr = cameFrom[curr];
        }

        // Simplify collinear waypoints and snap final point
        List<double[]> simplified = new ArrayList<>();
        for (int i = 0; i < path.size(); i++) {
            if (i == 0 || i == path.size() - 1 || i % 2 == 0) {
                simplified.add(path.get(i));
            }
        }
        if (bestIdx == goalIdx && !simplified.isEmpty()) {
            simplified.set(simplified.size() - 1, new double[]{goalX, goalY});
        }
        return simplified.isEmpty() ? direct : simplified;
    }
}
