package ua.talos.gis.internal.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import ua.talos.gis.api.HeightmapGridDto;
import ua.talos.gis.api.TerrainBrushOp;
import ua.talos.gis.api.TerrainMapDto;
import ua.talos.shared.api.ResourceNotFoundException;
import ua.talos.shared.api.StorageProperties;
import ua.talos.shared.api.ValidationException;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Manages local binary float32 multi-resolution DEM pyramids (dem_lod0..2.f32 + dem_meta.json),
 * O(1) bilinear elevation sampling cache, terrain sculpting brushes, and manual DEM file import.
 *
 * <p>Grid orientation:
 * <ul>
 *   <li>row 0 = North (maxLat), row (rows - 1) = South (minLat)</li>
 *   <li>col 0 = West (minLon), col (cols - 1) = East (maxLon)</li>
 * </ul>
 */
@Service
public class TerrainGridStore {

    private final StorageProperties storageProperties;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<UUID, LoadedHeightGrid> cache = new ConcurrentHashMap<>();

    public TerrainGridStore(StorageProperties storageProperties, ObjectMapper objectMapper) {
        this.storageProperties = storageProperties;
        this.objectMapper = objectMapper;
    }

    public record LoadedHeightGrid(
            UUID mapId,
            int cols,
            int rows,
            double minLon,
            double minLat,
            double maxLon,
            double maxLat,
            double widthM,
            double heightM,
            double minElevationM,
            double maxElevationM,
            float[] elevations
    ) {
        /**
         * O(1) bilinear elevation lookup in meters above sea level.
         */
        public double sample(double lon, double lat) {
            double lonSpan = maxLon - minLon;
            double latSpan = maxLat - minLat;
            double u = lonSpan > 1e-12 ? GeoMath.clamp((lon - minLon) / lonSpan, 0.0, 1.0) : 0.5;
            double v = latSpan > 1e-12 ? GeoMath.clamp((maxLat - lat) / latSpan, 0.0, 1.0) : 0.5;

            double gx = u * (cols - 1);
            double gy = v * (rows - 1);
            int x0 = (int) Math.floor(gx);
            int y0 = (int) Math.floor(gy);
            int x1 = Math.min(x0 + 1, cols - 1);
            int y1 = Math.min(y0 + 1, rows - 1);
            double tx = gx - x0;
            double ty = gy - y0;

            double z00 = elevations[y0 * cols + x0];
            double z10 = elevations[y0 * cols + x1];
            double z01 = elevations[y1 * cols + x0];
            double z11 = elevations[y1 * cols + x1];

            double top = z00 + (z10 - z00) * tx;
            double bottom = z01 + (z11 - z01) * tx;
            return top + (bottom - top) * ty;
        }

        public double lonForCol(int col) {
            return minLon + (col / (double) Math.max(1, cols - 1)) * (maxLon - minLon);
        }

        public double latForRow(int row) {
            return maxLat - (row / (double) Math.max(1, rows - 1)) * (maxLat - minLat);
        }

        public float get(int col, int row) {
            return elevations[row * cols + col];
        }
    }

    public record SavedGridResult(
            int cols,
            int rows,
            double resolutionM,
            double minElevationM,
            double maxElevationM,
            Map<String, Object> lodManifest,
            String storagePath
    ) {
    }

    public SavedGridResult saveGrid(
            UUID mapId,
            int cols,
            int rows,
            double minLon,
            double minLat,
            double maxLon,
            double maxLat,
            double widthM,
            double heightM,
            float[] lod0Elevations,
            String demSource
    ) {
        if (cols < 5 || rows < 5 || lod0Elevations == null || lod0Elevations.length != cols * rows) {
            throw new ValidationException("INVALID_DEM_GRID", "Invalid heightmap grid dimensions");
        }

        float minElev = Float.POSITIVE_INFINITY;
        float maxElev = Float.NEGATIVE_INFINITY;
        float[] clean = new float[lod0Elevations.length];
        for (int i = 0; i < lod0Elevations.length; i++) {
            float v = Float.isFinite(lod0Elevations[i]) ? lod0Elevations[i] : 0.0f;
            clean[i] = v;
            if (v < minElev) minElev = v;
            if (v > maxElev) maxElev = v;
        }
        if (!Float.isFinite(minElev)) {
            minElev = 0f;
            maxElev = 0f;
        }

        int lod1Cols = Math.max(9, (cols + 1) / 2);
        int lod1Rows = Math.max(9, (rows + 1) / 2);
        int lod2Cols = Math.max(5, (lod1Cols + 1) / 2);
        int lod2Rows = Math.max(5, (lod1Rows + 1) / 2);

        float[] lod1 = downsampleBilinear(clean, cols, rows, lod1Cols, lod1Rows);
        float[] lod2 = downsampleBilinear(clean, cols, rows, lod2Cols, lod2Rows);

        double res0 = Math.max(widthM / Math.max(1, cols - 1), heightM / Math.max(1, rows - 1));
        double res1 = Math.max(widthM / Math.max(1, lod1Cols - 1), heightM / Math.max(1, lod1Rows - 1));
        double res2 = Math.max(widthM / Math.max(1, lod2Cols - 1), heightM / Math.max(1, lod2Rows - 1));

        Path mapDir = mapDir(mapId);
        try {
            Files.createDirectories(mapDir);
            writeFloat32File(mapDir.resolve("dem_lod0.f32"), clean);
            writeFloat32File(mapDir.resolve("dem_lod1.f32"), lod1);
            writeFloat32File(mapDir.resolve("dem_lod2.f32"), lod2);
        } catch (IOException ex) {
            throw new ValidationException("DEM_STORAGE_ERROR", "Failed to write heightmap files: " + ex.getMessage());
        }

        List<Map<String, Object>> lodLevels = List.of(
                Map.of("lod", 0, "file", "dem_lod0.f32", "cols", cols, "rows", rows, "resolutionM", round2(res0)),
                Map.of("lod", 1, "file", "dem_lod1.f32", "cols", lod1Cols, "rows", lod1Rows, "resolutionM", round2(res1)),
                Map.of("lod", 2, "file", "dem_lod2.f32", "cols", lod2Cols, "rows", lod2Rows, "resolutionM", round2(res2))
        );

        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("encoding", "float32le");
        manifest.put("orientation", "north_to_south_west_to_east");
        manifest.put("demSource", demSource == null ? "SYNTHETIC" : demSource);
        manifest.put("lods", lodLevels);

        Map<String, Object> meta = new LinkedHashMap<>(manifest);
        meta.put("mapId", mapId.toString());
        meta.put("cols", cols);
        meta.put("rows", rows);
        meta.put("minLon", minLon);
        meta.put("minLat", minLat);
        meta.put("maxLon", maxLon);
        meta.put("maxLat", maxLat);
        meta.put("widthM", widthM);
        meta.put("heightM", heightM);
        meta.put("minElevationM", minElev);
        meta.put("maxElevationM", maxElev);

        try {
            Path metaPath = mapDir.resolve("dem_meta.json");
            Path tmpMeta = mapDir.resolve("dem_meta.json.tmp");
            Files.writeString(tmpMeta, objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(meta), StandardCharsets.UTF_8);
            Files.move(tmpMeta, metaPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            // Retry non-atomic move on filesystems that don't support atomic move
            try {
                Files.writeString(mapDir.resolve("dem_meta.json"), objectMapper.writeValueAsString(meta), StandardCharsets.UTF_8);
            } catch (IOException ignored) {
                // Non-fatal; DB holds manifest
            }
        }

        LoadedHeightGrid loaded = new LoadedHeightGrid(
                mapId, cols, rows, minLon, minLat, maxLon, maxLat, widthM, heightM, minElev, maxElev, clean
        );
        cache.put(mapId, loaded);

        return new SavedGridResult(
                cols, rows, round2(res0), minElev, maxElev, manifest, mapId.toString()
        );
    }

    public LoadedHeightGrid loadGrid(TerrainMapDto map) {
        return cache.computeIfAbsent(map.id(), id -> readLod0FromDisk(map));
    }

    public HeightmapGridDto loadHeightmapLod(TerrainMapDto map, int requestedLod) {
        int lod = GeoMath.clampInt(requestedLod, 0, 2);
        if (lod == 0) {
            LoadedHeightGrid g = loadGrid(map);
            return new HeightmapGridDto(
                    map.id(), 0, g.cols(), g.rows(),
                    g.minLon(), g.minLat(), g.maxLon(), g.maxLat(),
                    g.widthM(), g.heightM(), g.minElevationM(), g.maxElevationM(),
                    g.elevations().clone()
            );
        }

        int lod1Cols = Math.max(9, (map.demGridCols() + 1) / 2);
        int lod1Rows = Math.max(9, (map.demGridRows() + 1) / 2);
        int cols = lod == 1 ? lod1Cols : Math.max(5, (lod1Cols + 1) / 2);
        int rows = lod == 1 ? lod1Rows : Math.max(5, (lod1Rows + 1) / 2);

        Path lodFile = mapDir(map.id()).resolve("dem_lod" + lod + ".f32");
        float[] elevations;
        if (Files.isRegularFile(lodFile)) {
            elevations = readFloat32File(lodFile, cols * rows);
        } else {
            LoadedHeightGrid g = loadGrid(map);
            elevations = downsampleBilinear(g.elevations(), g.cols(), g.rows(), cols, rows);
        }

        return new HeightmapGridDto(
                map.id(), lod, cols, rows,
                map.minLon(), map.minLat(), map.maxLon(), map.maxLat(),
                map.widthM(), map.heightM(), map.minElevationM(), map.maxElevationM(),
                elevations
        );
    }

    public SavedGridResult applyBrush(
            TerrainMapDto map,
            TerrainBrushOp op,
            double lon,
            double lat,
            double radiusM,
            double strengthM,
            Double targetElevationM,
            Double endLon,
            Double endLat
    ) {
        if (op == null) {
            throw new ValidationException("INVALID_BRUSH_OP", "Brush operation must be provided");
        }
        double clampedRadius = GeoMath.clamp(radiusM <= 0 ? 120.0 : radiusM, 5.0, 25_000.0);
        double clampedStrength = GeoMath.clamp(strengthM == 0 ? 5.0 : strengthM, -500.0, 500.0);

        LoadedHeightGrid current = loadGrid(map);
        float[] updated = applyBrushToGrid(
                current, op, lon, lat, clampedRadius, clampedStrength, targetElevationM, endLon, endLat
        );

        String demSource = map.lodManifest() != null && map.lodManifest().get("demSource") != null
                ? String.valueOf(map.lodManifest().get("demSource"))
                : "EDITED";

        return saveGrid(
                map.id(),
                current.cols(),
                current.rows(),
                current.minLon(),
                current.minLat(),
                current.maxLon(),
                current.maxLat(),
                current.widthM(),
                current.heightM(),
                updated,
                demSource
        );
    }

    /**
     * Pure functional terrain brush sculpting used both by service and unit tests.
     */
    public static float[] applyBrushToGrid(
            LoadedHeightGrid grid,
            TerrainBrushOp op,
            double lon,
            double lat,
            double radiusM,
            double strengthM,
            Double targetElevationM,
            Double endLon,
            Double endLat
    ) {
        int cols = grid.cols();
        int rows = grid.rows();
        float[] src = grid.elevations();
        float[] out = src.clone();

        double refLat = 0.5 * (grid.minLat() + grid.maxLat());
        double mLon = GeoMath.metersPerDegreeLon(refLat);
        double mLat = GeoMath.metersPerDegreeLat(refLat);
        double targetElev = targetElevationM != null ? targetElevationM : grid.sample(lon, lat);

        double tEndLon = endLon != null ? endLon : lon;
        double tEndLat = endLat != null ? endLat : lat;
        double trenchDepth = Math.abs(strengthM);
        if (trenchDepth < 0.2) {
            trenchDepth = 2.2;
        }

        for (int r = 0; r < rows; r++) {
            double cellLat = grid.latForRow(r);
            for (int c = 0; c < cols; c++) {
                double cellLon = grid.lonForCol(c);
                int idx = r * cols + c;

                if (op == TerrainBrushOp.TRENCH) {
                    double dist = GeoMath.pointToSegmentDistanceM(cellLon, cellLat, lon, lat, tEndLon, tEndLat);
                    if (dist <= radiusM) {
                        double innerHalf = radiusM * 0.45;
                        double factor;
                        if (dist <= innerHalf) {
                            factor = 1.0;
                        } else {
                            double t = (dist - innerHalf) / Math.max(1e-6, radiusM - innerHalf);
                            factor = 0.5 * (1.0 + Math.cos(Math.PI * t));
                        }
                        out[idx] = (float) (src[idx] - trenchDepth * factor);
                    }
                    continue;
                }

                double dx = (cellLon - lon) * mLon;
                double dy = (cellLat - lat) * mLat;
                double dist = Math.hypot(dx, dy);
                if (dist > radiusM) {
                    continue;
                }

                double w = 0.5 * (1.0 + Math.cos(Math.PI * dist / radiusM));
                switch (op) {
                    case RAISE -> out[idx] = (float) (src[idx] + Math.abs(strengthM) * w);
                    case LOWER -> out[idx] = (float) (src[idx] - Math.abs(strengthM) * w);
                    case FLATTEN -> {
                        double blend = GeoMath.clamp(w * GeoMath.clamp(Math.abs(strengthM) / 10.0, 0.25, 1.0), 0.0, 1.0);
                        out[idx] = (float) (src[idx] * (1.0 - blend) + targetElev * blend);
                    }
                    case SMOOTH -> {
                        double sum = 0.0;
                        int count = 0;
                        for (int dr = -1; dr <= 1; dr++) {
                            int nr = r + dr;
                            if (nr < 0 || nr >= rows) continue;
                            for (int dc = -1; dc <= 1; dc++) {
                                int nc = c + dc;
                                if (nc < 0 || nc >= cols) continue;
                                sum += src[nr * cols + nc];
                                count++;
                            }
                        }
                        double avg = count > 0 ? sum / count : src[idx];
                        double blend = GeoMath.clamp(w * GeoMath.clamp(Math.abs(strengthM), 0.15, 1.0), 0.0, 1.0);
                        out[idx] = (float) (src[idx] * (1.0 - blend) + avg * blend);
                    }
                    default -> {
                    }
                }
            }
        }
        return out;
    }

    /**
     * Parses manual DEM upload (.asc Esri ASCII Grid, .json height grid, or uncompressed .tif/.tiff GeoTIFF)
     * and resamples onto the map's heightmap pyramid.
     */
    public SavedGridResult importDemFile(TerrainMapDto map, String filename, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new ValidationException("EMPTY_DEM_FILE", "Uploaded DEM file is empty");
        }
        String lower = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        ParsedDem parsed;
        if (lower.endsWith(".asc") || lower.endsWith(".grd")) {
            parsed = parseEsriAsciiGrid(bytes);
        } else if (lower.endsWith(".json")) {
            parsed = parseJsonDem(bytes);
        } else if (lower.endsWith(".tif") || lower.endsWith(".tiff")) {
            parsed = parseUncompressedTiffDem(bytes);
        } else {
            // Try ASCII / JSON auto-detection
            String trimmedStart = new String(bytes, 0, Math.min(bytes.length, 64), StandardCharsets.UTF_8).trim();
            if (trimmedStart.startsWith("{")) {
                parsed = parseJsonDem(bytes);
            } else if (trimmedStart.toLowerCase(Locale.ROOT).startsWith("ncols")) {
                parsed = parseEsriAsciiGrid(bytes);
            } else {
                throw new ValidationException("UNSUPPORTED_DEM_FORMAT",
                        "Supported DEM formats: Esri ASCII Grid (.asc), JSON grid (.json), uncompressed GeoTIFF (.tif/.tiff)");
            }
        }

        int targetCols = GeoMath.clampInt(parsed.cols(), 33, 257);
        int targetRows = GeoMath.clampInt(parsed.rows(), 33, 257);
        float[] resampled = (parsed.cols() == targetCols && parsed.rows() == targetRows)
                ? parsed.elevations()
                : downsampleBilinear(parsed.elevations(), parsed.cols(), parsed.rows(), targetCols, targetRows);

        return saveGrid(
                map.id(),
                targetCols,
                targetRows,
                map.minLon(),
                map.minLat(),
                map.maxLon(),
                map.maxLat(),
                map.widthM(),
                map.heightM(),
                resampled,
                "MANUAL_IMPORT:" + parsed.format()
        );
    }

    public void deleteMapStorage(UUID mapId) {
        cache.remove(mapId);
        Path dir = mapDir(mapId);
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    /**
     * Generates deterministic multi-octave realistic rolling terrain for offline / synthetic fallback.
     */
    public static float[] generateSyntheticTerrain(
            int cols, int rows,
            double minLon, double minLat, double maxLon, double maxLat
    ) {
        float[] elev = new float[cols * rows];
        double baseElev = 240.0 + Math.abs((minLon * 13.7 + minLat * 7.3) % 90.0);
        double phase1 = (minLon * 3.1 + minLat * 5.7);
        double phase2 = (maxLon * 7.3 - minLat * 4.1);

        for (int r = 0; r < rows; r++) {
            double v = r / (double) Math.max(1, rows - 1);
            for (int c = 0; c < cols; c++) {
                double u = c / (double) Math.max(1, cols - 1);
                double ridge = 42.0 * Math.sin(u * Math.PI * 1.8 + phase1) * Math.cos(v * Math.PI * 1.4 + phase2);
                double hills = 22.0 * Math.sin((u * 3.6 + v * 2.1) * Math.PI + 0.7)
                        + 12.0 * Math.cos((u * 5.4 - v * 4.8) * Math.PI);
                double micro = 4.5 * Math.sin(u * 19.0 + v * 11.0) * Math.cos(v * 17.0 - u * 9.0);
                // Gentle valley depression near center-south
                double valleyDist = Math.abs(v - 0.62 - 0.08 * Math.sin(u * Math.PI * 2.0));
                double valley = -28.0 * Math.exp(-(valleyDist * valleyDist) / 0.014);
                elev[r * cols + c] = (float) Math.max(5.0, baseElev + ridge + hills + micro + valley);
            }
        }
        return elev;
    }

    public static float[] downsampleBilinear(float[] src, int srcCols, int srcRows, int dstCols, int dstRows) {
        float[] dst = new float[dstCols * dstRows];
        for (int r = 0; r < dstRows; r++) {
            double gy = (r / (double) Math.max(1, dstRows - 1)) * (srcRows - 1);
            int y0 = (int) Math.floor(gy);
            int y1 = Math.min(y0 + 1, srcRows - 1);
            double ty = gy - y0;
            for (int c = 0; c < dstCols; c++) {
                double gx = (c / (double) Math.max(1, dstCols - 1)) * (srcCols - 1);
                int x0 = (int) Math.floor(gx);
                int x1 = Math.min(x0 + 1, srcCols - 1);
                double tx = gx - x0;

                double z00 = src[y0 * srcCols + x0];
                double z10 = src[y0 * srcCols + x1];
                double z01 = src[y1 * srcCols + x0];
                double z11 = src[y1 * srcCols + x1];
                double top = z00 + (z10 - z00) * tx;
                double bot = z01 + (z11 - z01) * tx;
                dst[r * dstCols + c] = (float) (top + (bot - top) * ty);
            }
        }
        return dst;
    }

    private Path mapDir(UUID mapId) {
        return storageProperties.mapsDir().resolve(mapId.toString());
    }

    private LoadedHeightGrid readLod0FromDisk(TerrainMapDto map) {
        Path file = mapDir(map.id()).resolve("dem_lod0.f32");
        if (!Files.isRegularFile(file)) {
            throw new ResourceNotFoundException("DEM_NOT_FOUND", "Heightmap file missing for map: " + map.id());
        }
        int expected = map.demGridCols() * map.demGridRows();
        float[] elev = readFloat32File(file, expected);
        return new LoadedHeightGrid(
                map.id(),
                map.demGridCols(),
                map.demGridRows(),
                map.minLon(),
                map.minLat(),
                map.maxLon(),
                map.maxLat(),
                map.widthM(),
                map.heightM(),
                map.minElevationM(),
                map.maxElevationM(),
                elev
        );
    }

    private static void writeFloat32File(Path target, float[] values) throws IOException {
        ByteBuffer buf = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : values) {
            buf.putFloat(v);
        }
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(tmp, buf.array());
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static float[] readFloat32File(Path file, int expectedCount) {
        try {
            byte[] bytes = Files.readAllBytes(file);
            if (bytes.length < expectedCount * 4) {
                throw new ValidationException("CORRUPT_DEM_FILE", "Heightmap binary truncated: " + file.getFileName());
            }
            ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            float[] out = new float[expectedCount];
            for (int i = 0; i < expectedCount; i++) {
                out[i] = buf.getFloat();
            }
            return out;
        } catch (IOException ex) {
            throw new ValidationException("DEM_READ_ERROR", "Failed to read heightmap: " + ex.getMessage());
        }
    }

    private record ParsedDem(int cols, int rows, float[] elevations, String format) {
    }

    private ParsedDem parseEsriAsciiGrid(byte[] bytes) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))) {
            int cols = -1;
            int rows = -1;
            double noData = -9999.0;
            List<Float> values = new ArrayList<>();
            boolean readingData = false;

            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;

                if (!readingData) {
                    String[] parts = trimmed.split("\\s+");
                    String key = parts[0].toLowerCase(Locale.ROOT);
                    if ("ncols".equals(key) && parts.length >= 2) {
                        cols = Integer.parseInt(parts[1]);
                        continue;
                    } else if ("nrows".equals(key) && parts.length >= 2) {
                        rows = Integer.parseInt(parts[1]);
                        continue;
                    } else if (("xllcorner".equals(key) || "xllcenter".equals(key)
                            || "yllcorner".equals(key) || "yllcenter".equals(key)
                            || "cellsize".equals(key)) && parts.length >= 2) {
                        continue;
                    } else if ("nodata_value".equals(key) && parts.length >= 2) {
                        noData = Double.parseDouble(parts[1]);
                        continue;
                    } else {
                        readingData = true;
                    }
                }
                for (String token : trimmed.split("\\s+")) {
                    if (token.isEmpty()) continue;
                    double v = Double.parseDouble(token);
                    values.add(Math.abs(v - noData) < 1e-6 ? 0.0f : (float) v);
                }
            }

            if (cols < 2 || rows < 2 || values.size() < cols * rows) {
                throw new ValidationException("INVALID_ASCII_DEM",
                        "Invalid Esri ASCII Grid: expected " + cols + "x" + rows + " values, found " + values.size());
            }
            float[] arr = new float[cols * rows];
            for (int i = 0; i < arr.length; i++) {
                arr[i] = values.get(i);
            }
            return new ParsedDem(cols, rows, arr, "ESRI_ASCII");
        } catch (ValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ValidationException("INVALID_ASCII_DEM", "Failed to parse Esri ASCII Grid: " + ex.getMessage());
        }
    }

    private ParsedDem parseJsonDem(byte[] bytes) {
        try {
            JsonNode root = objectMapper.readTree(bytes);
            if (root.has("grid") && root.get("grid").isArray()) {
                JsonNode gridNode = root.get("grid");
                int rows = gridNode.size();
                int cols = rows > 0 && gridNode.get(0).isArray() ? gridNode.get(0).size() : 0;
                if (cols < 2 || rows < 2) {
                    throw new ValidationException("INVALID_JSON_DEM", "JSON DEM 2D grid must be at least 2x2");
                }
                float[] arr = new float[cols * rows];
                for (int r = 0; r < rows; r++) {
                    JsonNode rowNode = gridNode.get(r);
                    for (int c = 0; c < cols; c++) {
                        arr[r * cols + c] = (float) rowNode.get(c).asDouble(0.0);
                    }
                }
                return new ParsedDem(cols, rows, arr, "JSON");
            }

            int cols = root.path("cols").asInt(0);
            int rows = root.path("rows").asInt(0);
            JsonNode elevNode = root.path("elevations");
            if (cols < 2 || rows < 2 || !elevNode.isArray() || elevNode.size() < cols * rows) {
                throw new ValidationException("INVALID_JSON_DEM", "JSON DEM requires cols, rows, and elevations[]");
            }
            float[] arr = new float[cols * rows];
            for (int i = 0; i < arr.length; i++) {
                arr[i] = (float) elevNode.get(i).asDouble(0.0);
            }
            return new ParsedDem(cols, rows, arr, "JSON");
        } catch (ValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ValidationException("INVALID_JSON_DEM", "Failed to parse JSON DEM: " + ex.getMessage());
        }
    }

    /**
     * Minimal baseline uncompressed single-band GeoTIFF DEM reader (16-bit integer or 32-bit IEEE float).
     */
    private ParsedDem parseUncompressedTiffDem(byte[] bytes) {
        if (bytes.length < 16) {
            throw new ValidationException("INVALID_TIFF", "TIFF file too small");
        }
        ByteOrder order;
        if (bytes[0] == 'I' && bytes[1] == 'I') {
            order = ByteOrder.LITTLE_ENDIAN;
        } else if (bytes[0] == 'M' && bytes[1] == 'M') {
            order = ByteOrder.BIG_ENDIAN;
        } else {
            throw new ValidationException("INVALID_TIFF", "Invalid TIFF byte-order header");
        }
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(order);
        int magic = Short.toUnsignedInt(buf.getShort(2));
        if (magic != 42) {
            throw new ValidationException("INVALID_TIFF", "Unsupported TIFF magic number: " + magic);
        }
        int ifdOffset = buf.getInt(4);
        if (ifdOffset < 8 || ifdOffset + 2 > bytes.length) {
            throw new ValidationException("INVALID_TIFF", "Invalid TIFF IFD offset");
        }
        int numEntries = Short.toUnsignedInt(buf.getShort(ifdOffset));

        int width = 0;
        int height = 0;
        int bitsPerSample = 16;
        int compression = 1;
        int sampleFormat = 1; // 1=uint, 2=int, 3=float
        List<Integer> stripOffsets = new ArrayList<>();
        List<Integer> stripByteCounts = new ArrayList<>();

        for (int i = 0; i < numEntries; i++) {
            int entryPos = ifdOffset + 2 + i * 12;
            if (entryPos + 12 > bytes.length) break;
            int tag = Short.toUnsignedInt(buf.getShort(entryPos));
            int type = Short.toUnsignedInt(buf.getShort(entryPos + 2));
            int count = buf.getInt(entryPos + 4);
            int valueOffsetPos = entryPos + 8;

            switch (tag) {
                case 256 -> width = readTiffScalarInt(buf, type, valueOffsetPos);
                case 257 -> height = readTiffScalarInt(buf, type, valueOffsetPos);
                case 258 -> bitsPerSample = readTiffScalarInt(buf, type, valueOffsetPos);
                case 259 -> compression = readTiffScalarInt(buf, type, valueOffsetPos);
                case 273 -> stripOffsets = readTiffIntArray(buf, type, count, valueOffsetPos);
                case 279 -> stripByteCounts = readTiffIntArray(buf, type, count, valueOffsetPos);
                case 339 -> sampleFormat = readTiffScalarInt(buf, type, valueOffsetPos);
                default -> {
                }
            }
        }

        if (compression != 1) {
            throw new ValidationException("UNSUPPORTED_TIFF",
                    "Only uncompressed baseline GeoTIFF (compression=1) is supported directly; found compression=" + compression);
        }
        if (width < 2 || height < 2 || stripOffsets.isEmpty()) {
            throw new ValidationException("INVALID_TIFF", "Missing required GeoTIFF image dimensions or strip offsets");
        }
        if (bitsPerSample != 16 && bitsPerSample != 32) {
            throw new ValidationException("UNSUPPORTED_TIFF",
                    "Only 16-bit integer and 32-bit float GeoTIFF DEMs are supported; found bitsPerSample=" + bitsPerSample);
        }

        int totalPixels = width * height;
        float[] elevations = new float[totalPixels];
        int bytesPerPixel = bitsPerSample / 8;
        int pixelIdx = 0;

        for (int s = 0; s < stripOffsets.size() && pixelIdx < totalPixels; s++) {
            int offset = stripOffsets.get(s);
            int byteCount = s < stripByteCounts.size() ? stripByteCounts.get(s) : (totalPixels - pixelIdx) * bytesPerPixel;
            if (offset < 0 || offset + byteCount > bytes.length) {
                throw new ValidationException("INVALID_TIFF", "TIFF strip out of bounds");
            }
            int end = offset + byteCount;
            for (int pos = offset; pos + bytesPerPixel <= end && pixelIdx < totalPixels; pos += bytesPerPixel) {
                if (bitsPerSample == 32 && sampleFormat == 3) {
                    elevations[pixelIdx++] = buf.getFloat(pos);
                } else if (bitsPerSample == 32) {
                    elevations[pixelIdx++] = buf.getInt(pos);
                } else if (sampleFormat == 2) {
                    elevations[pixelIdx++] = buf.getShort(pos);
                } else {
                    elevations[pixelIdx++] = Short.toUnsignedInt(buf.getShort(pos));
                }
            }
        }

        if (pixelIdx < totalPixels) {
            throw new ValidationException("INVALID_TIFF", "Incomplete GeoTIFF pixel data");
        }
        return new ParsedDem(width, height, elevations, "GEOTIFF");
    }

    private static int readTiffScalarInt(ByteBuffer buf, int type, int valueOffsetPos) {
        return switch (type) {
            case 3 -> Short.toUnsignedInt(buf.getShort(valueOffsetPos));
            case 4 -> buf.getInt(valueOffsetPos);
            default -> buf.getInt(valueOffsetPos);
        };
    }

    private static List<Integer> readTiffIntArray(ByteBuffer buf, int type, int count, int valueOffsetPos) {
        List<Integer> list = new ArrayList<>(Math.max(1, count));
        int elemSize = type == 3 ? 2 : 4;
        if (count == 1) {
            list.add(readTiffScalarInt(buf, type, valueOffsetPos));
            return list;
        }
        if (count * elemSize <= 4) {
            for (int i = 0; i < count; i++) {
                list.add(type == 3
                        ? Short.toUnsignedInt(buf.getShort(valueOffsetPos + i * 2))
                        : buf.getInt(valueOffsetPos + i * 4));
            }
            return list;
        }
        int arrayOffset = buf.getInt(valueOffsetPos);
        for (int i = 0; i < count; i++) {
            int pos = arrayOffset + i * elemSize;
            if (pos + elemSize > buf.limit()) break;
            list.add(type == 3 ? Short.toUnsignedInt(buf.getShort(pos)) : buf.getInt(pos));
        }
        return list;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
