package ua.talos.gis.internal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import ua.talos.gis.api.BaseTileSourceDto;
import ua.talos.gis.api.TileSourceKind;
import ua.talos.gis.internal.persistence.BaseTileSourceRepository;
import ua.talos.shared.api.StorageProperties;
import ua.talos.shared.api.ValidationException;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Local caching XYZ tile proxy with graceful matte-gray offline fallback PNG generation
 * and Zip Slip protected offline XYZ archive import.
 */
@Service
public class TileProxyService {

    private static final Logger log = LoggerFactory.getLogger(TileProxyService.class);
    private static final Pattern SAFE_SOURCE_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{1,64}$");
    private static final Pattern ZIP_TILE_PATH = Pattern.compile("(?:^|.*/)(\\d{1,2})/(\\d+)/(\\d+)\\.(png|jpg|jpeg|webp)$", Pattern.CASE_INSENSITIVE);
    private static final MediaType MEDIA_WEBP = MediaType.parseMediaType("image/webp");

    private final BaseTileSourceRepository sourceRepo;
    private final StorageProperties storageProperties;
    private final HttpClient httpClient;

    public TileProxyService(BaseTileSourceRepository sourceRepo, StorageProperties storageProperties) {
        this.sourceRepo = sourceRepo;
        this.storageProperties = storageProperties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public record TileResponse(byte[] bytes, MediaType mediaType, String cacheStatus) {
    }

    public record TileArchiveImportReport(
            String sourceCode,
            int tilesImported,
            int skippedEntries,
            Integer minZoom,
            Integer maxZoom
    ) {
    }

    public TileResponse getTile(String sourceCode, int z, int x, int y) {
        String safeSource = sanitizeSourceCode(sourceCode);
        validateTileCoords(z, x, y);

        // 1. Check local disk cache (PNG / JPG / WEBP)
        Optional<TileResponse> cached = readCachedTile(safeSource, z, x, y);
        if (cached.isPresent()) {
            return cached.get();
        }

        // 2. Fetch upstream if source is configured, enabled, and RASTER_XYZ
        Optional<BaseTileSourceDto> sourceOpt = sourceRepo.findByCode(safeSource);
        if (sourceOpt.isPresent()) {
            BaseTileSourceDto source = sourceOpt.get();
            if (source.enabled() && source.kind() == TileSourceKind.RASTER_XYZ
                    && z >= source.minZoom() && z <= source.maxZoom()) {
                Optional<TileResponse> fetched = fetchAndCacheTile(source, safeSource, z, x, y);
                if (fetched.isPresent()) {
                    return fetched.get();
                }
            }
        }

        // 3. Offline / unavailable fallback: clean matte-gray grid PNG so MapLibre never fails
        return new TileResponse(generateOfflineFallbackTilePng(safeSource, z, x, y), MediaType.IMAGE_PNG, "OFFLINE_FALLBACK");
    }

    /**
     * Pre-caches a bounded set of tiles covering the given BBox across up to 3 zoom levels.
     * Fails gracefully without throwing when offline.
     */
    public int prefetchTilesForBbox(
            String sourceCode,
            double minLon,
            double minLat,
            double maxLon,
            double maxLat,
            int maxTiles
    ) {
        String safeSource = sanitizeSourceCode(sourceCode);
        Optional<BaseTileSourceDto> sourceOpt = sourceRepo.findByCode(safeSource);
        if (sourceOpt.isEmpty() || !sourceOpt.get().enabled() || sourceOpt.get().kind() != TileSourceKind.RASTER_XYZ) {
            return 0;
        }
        BaseTileSourceDto source = sourceOpt.get();
        int cap = GeoMath.clampInt(maxTiles, 1, 120);

        // Find base zoom where bbox spans at most 2x2 tiles
        int baseZoom = source.minZoom();
        for (int z = Math.max(source.minZoom(), 4); z <= Math.min(source.maxZoom(), 15); z++) {
            int txMin = GeoMath.lonToTileX(minLon, z);
            int txMax = GeoMath.lonToTileX(maxLon, z);
            int tyMin = GeoMath.latToTileY(maxLat, z);
            int tyMax = GeoMath.latToTileY(minLat, z);
            long count = (long) (txMax - txMin + 1) * (tyMax - tyMin + 1);
            if (count <= 4) {
                baseZoom = z;
            } else {
                break;
            }
        }

        int cachedCount = 0;
        int consecutiveFailures = 0;
        for (int dz = 0; dz <= 2 && cachedCount < cap; dz++) {
            int z = baseZoom + dz;
            if (z > source.maxZoom()) break;
            int txMin = GeoMath.lonToTileX(minLon, z);
            int txMax = GeoMath.lonToTileX(maxLon, z);
            int tyMin = GeoMath.latToTileY(maxLat, z);
            int tyMax = GeoMath.latToTileY(minLat, z);

            for (int x = txMin; x <= txMax && cachedCount < cap; x++) {
                for (int y = tyMin; y <= tyMax && cachedCount < cap; y++) {
                    if (readCachedTile(safeSource, z, x, y).isPresent()) {
                        cachedCount++;
                        continue;
                    }
                    Optional<TileResponse> fetched = fetchAndCacheTile(source, safeSource, z, x, y);
                    if (fetched.isPresent()) {
                        cachedCount++;
                        consecutiveFailures = 0;
                    } else {
                        consecutiveFailures++;
                        if (consecutiveFailures >= 3) {
                            log.debug("Stopping tile prefetch for '{}' after {} consecutive failures (likely offline)",
                                    safeSource, consecutiveFailures);
                            return cachedCount;
                        }
                    }
                }
            }
        }
        return cachedCount;
    }

    /**
     * Stitches locally cached (or freshly fetched) raster tiles covering the exact BBox
     * into a crisp PNG texture (up to 1280px) saved locally under storage/maps/<mapId>/ for 3D terrain draping.
     */
    public byte[] renderStitchedBasemapForBbox(
            UUID mapId,
            String sourceCode,
            double minLon,
            double minLat,
            double maxLon,
            double maxLat
    ) {
        String safeSource = sanitizeSourceCode(sourceCode);
        Path mapDir = storageProperties.mapsDir().resolve(mapId.toString());
        Path cachedTexture = mapDir.resolve("basemap_" + safeSource + ".png");
        try {
            if (Files.isRegularFile(cachedTexture) && Files.size(cachedTexture) > 256) {
                return Files.readAllBytes(cachedTexture);
            }
        } catch (IOException ignored) {
        }

        Optional<BaseTileSourceDto> sourceOpt = sourceRepo.findByCode(safeSource);
        int minZ = sourceOpt.map(BaseTileSourceDto::minZoom).orElse(2);
        int maxZ = Math.min(sourceOpt.map(BaseTileSourceDto::maxZoom).orElse(16), 16);

        // Pick highest zoom where tile count <= 36 (up to ~1536x1536 source mosaic)
        int zoom = Math.max(minZ, 4);
        for (int z = zoom; z <= maxZ; z++) {
            int txMin = GeoMath.lonToTileX(minLon, z);
            int txMax = GeoMath.lonToTileX(maxLon, z);
            int tyMin = GeoMath.latToTileY(maxLat, z);
            int tyMax = GeoMath.latToTileY(minLat, z);
            long count = (long) (txMax - txMin + 1) * (tyMax - tyMin + 1);
            if (count <= 36) {
                zoom = z;
            } else {
                break;
            }
        }

        int txMin = GeoMath.lonToTileX(minLon, zoom);
        int txMax = GeoMath.lonToTileX(maxLon, zoom);
        int tyMin = GeoMath.latToTileY(maxLat, zoom);
        int tyMax = GeoMath.latToTileY(minLat, zoom);

        int tilesX = Math.max(1, txMax - txMin + 1);
        int tilesY = Math.max(1, tyMax - tyMin + 1);
        int mosaicW = tilesX * 256;
        int mosaicH = tilesY * 256;

        BufferedImage mosaic = new BufferedImage(mosaicW, mosaicH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = mosaic.createGraphics();
        try {
            g.setColor(new java.awt.Color(0x23, 0x26, 0x2b));
            g.fillRect(0, 0, mosaicW, mosaicH);
            boolean anyRealTile = false;

            for (int tx = txMin; tx <= txMax; tx++) {
                for (int ty = tyMin; ty <= tyMax; ty++) {
                    TileResponse tile = getTile(safeSource, zoom, tx, ty);
                    if (!"OFFLINE_FALLBACK".equals(tile.cacheStatus())) {
                        anyRealTile = true;
                    }
                    try {
                        BufferedImage tileImg = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
                        if (tileImg != null) {
                            g.drawImage(tileImg, (tx - txMin) * 256, (ty - tyMin) * 256, 256, 256, null);
                        }
                    } catch (IOException ignored) {
                    }
                }
            }

            // Pixel-accurate crop to exact BBox in Web Mercator space
            double pxLeft = (GeoMath.lonToTileXDouble(minLon, zoom) - txMin) * 256.0;
            double pxRight = (GeoMath.lonToTileXDouble(maxLon, zoom) - txMin) * 256.0;
            double pxTop = (GeoMath.latToTileYDouble(maxLat, zoom) - tyMin) * 256.0;
            double pxBottom = (GeoMath.latToTileYDouble(minLat, zoom) - tyMin) * 256.0;

            int cx = GeoMath.clampInt((int) Math.floor(pxLeft), 0, mosaicW - 1);
            int cy = GeoMath.clampInt((int) Math.floor(pxTop), 0, mosaicH - 1);
            int cw = GeoMath.clampInt((int) Math.ceil(pxRight - pxLeft), 1, mosaicW - cx);
            int ch = GeoMath.clampInt((int) Math.ceil(pxBottom - pxTop), 1, mosaicH - cy);

            int maxDim = 1024;
            int outW = cw >= ch ? Math.min(maxDim, Math.max(512, cw)) : Math.max(256, (int) Math.round(Math.min(maxDim, Math.max(512, ch)) * ((double) cw / ch)));
            int outH = ch > cw ? Math.min(maxDim, Math.max(512, ch)) : Math.max(256, (int) Math.round(Math.min(maxDim, Math.max(512, cw)) * ((double) ch / cw)));

            BufferedImage cropped = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB);
            Graphics2D gOut = cropped.createGraphics();
            try {
                gOut.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                gOut.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                gOut.drawImage(mosaic, 0, 0, outW, outH, cx, cy, cx + cw, cy + ch, null);
            } finally {
                gOut.dispose();
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(cropped, "png", baos);
            byte[] pngBytes = baos.toByteArray();

            if (anyRealTile) {
                writeAtomically(cachedTexture, pngBytes);
            }
            return pngBytes;
        } catch (IOException ex) {
            throw new ValidationException("TEXTURE_STITCH_FAILED", "Failed to render basemap texture: " + ex.getMessage());
        } finally {
            g.dispose();
        }
    }

    /**
     * Imports a ZIP archive containing {z}/{x}/{y}.png|.jpg|.webp tiles into local disk cache.
     * Strictly protected against Zip Slip path traversal.
     */
    public TileArchiveImportReport importTileArchive(String sourceCode, byte[] zipBytes) {
        String safeSource = sanitizeSourceCode(sourceCode);
        if (zipBytes == null || zipBytes.length == 0) {
            throw new ValidationException("EMPTY_TILE_ARCHIVE", "Uploaded tile archive is empty");
        }

        Path sourceBaseDir = tilesRootDir().resolve(safeSource).toAbsolutePath().normalize();
        int imported = 0;
        int skipped = 0;
        Integer minZoom = null;
        Integer maxZoom = null;

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String rawName = entry.getName().replace('\\', '/');
                validateNoZipSlip(sourceBaseDir, rawName);

                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }

                Matcher m = ZIP_TILE_PATH.matcher(rawName);
                if (!m.matches()) {
                    skipped++;
                    zis.closeEntry();
                    continue;
                }

                int z = Integer.parseInt(m.group(1));
                int x = Integer.parseInt(m.group(2));
                int y = Integer.parseInt(m.group(3));
                String ext = m.group(4).toLowerCase(Locale.ROOT);
                if ("jpeg".equals(ext)) ext = "jpg";

                if (z < 0 || z > 22 || x < 0 || y < 0 || x >= (1 << z) || y >= (1 << z)) {
                    skipped++;
                    zis.closeEntry();
                    continue;
                }

                byte[] tileData = zis.readAllBytes();
                if (tileData.length == 0) {
                    skipped++;
                    zis.closeEntry();
                    continue;
                }

                Path target = sourceBaseDir.resolve(String.valueOf(z))
                        .resolve(String.valueOf(x))
                        .resolve(y + "." + ext)
                        .normalize();
                if (!target.startsWith(sourceBaseDir)) {
                    throw new ValidationException("ZIP_SLIP_DETECTED", "Archive entry escapes cache directory: " + rawName);
                }

                writeAtomically(target, tileData);
                imported++;
                minZoom = minZoom == null ? z : Math.min(minZoom, z);
                maxZoom = maxZoom == null ? z : Math.max(maxZoom, z);
                zis.closeEntry();
            }
        } catch (ValidationException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ValidationException("INVALID_TILE_ARCHIVE", "Failed to read tile ZIP archive: " + ex.getMessage());
        }

        return new TileArchiveImportReport(safeSource, imported, skipped, minZoom, maxZoom);
    }

    public static String sanitizeSourceCode(String sourceCode) {
        if (sourceCode == null || !SAFE_SOURCE_PATTERN.matcher(sourceCode.trim()).matches()) {
            throw new ValidationException("INVALID_SOURCE_CODE",
                    "Tile source code must match [a-zA-Z0-9_-]{1,64}: " + sourceCode);
        }
        return sourceCode.trim();
    }

    public static void validateTileCoords(int z, int x, int y) {
        if (z < 0 || z > 22) {
            throw new ValidationException("INVALID_TILE_COORDS", "Zoom must be between 0 and 22: " + z);
        }
        int max = (1 << z) - 1;
        if (x < 0 || x > max || y < 0 || y > max) {
            throw new ValidationException("INVALID_TILE_COORDS",
                    "Tile x/y out of range for z=" + z + ": x=" + x + ", y=" + y);
        }
    }

    public static byte[] generateOfflineFallbackTilePng(String sourceCode, int z, int x, int y) {
        BufferedImage img = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
        int bg = 0x23262B;
        int grid = 0x2F333A;
        int border = 0x363B43;
        int text = 0x5A626E;

        for (int py = 0; py < 256; py++) {
            boolean isBorderY = (py == 0 || py == 255);
            boolean isGridY = (py > 0 && py < 255 && (py % 32 == 0));
            for (int px = 0; px < 256; px++) {
                boolean isBorderX = (px == 0 || px == 255);
                boolean isGridX = (px > 0 && px < 255 && (px % 32 == 0));
                int rgb = (isBorderX || isBorderY) ? border : ((isGridX || isGridY) ? grid : bg);
                img.setRGB(px, py, rgb);
            }
        }

        // Pure-pixel 3x5 bitmap watermark for z/x/y (100% headless, zero native AWT/font dependency)
        drawMiniText(img, z + "/" + x + "/" + y, 8, 8, text);

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", baos);
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to encode fallback PNG tile", ex);
        }
    }

    private static void drawMiniText(BufferedImage img, String label, int startX, int startY, int rgb) {
        int cursorX = startX;
        for (int i = 0; i < label.length(); i++) {
            int[] glyph = miniGlyph(label.charAt(i));
            for (int row = 0; row < 5; row++) {
                int bits = glyph[row];
                for (int col = 0; col < 3; col++) {
                    if (((bits >> (2 - col)) & 1) == 1) {
                        int px = cursorX + col * 2;
                        int py = startY + row * 2;
                        if (px >= 1 && px + 1 < 255 && py >= 1 && py + 1 < 255) {
                            img.setRGB(px, py, rgb);
                            img.setRGB(px + 1, py, rgb);
                            img.setRGB(px, py + 1, rgb);
                            img.setRGB(px + 1, py + 1, rgb);
                        }
                    }
                }
            }
            cursorX += 8;
        }
    }

    private static int[] miniGlyph(char ch) {
        return switch (ch) {
            case '0' -> new int[]{0b111, 0b101, 0b101, 0b101, 0b111};
            case '1' -> new int[]{0b010, 0b110, 0b010, 0b010, 0b111};
            case '2' -> new int[]{0b111, 0b001, 0b111, 0b100, 0b111};
            case '3' -> new int[]{0b111, 0b001, 0b111, 0b001, 0b111};
            case '4' -> new int[]{0b101, 0b101, 0b111, 0b001, 0b001};
            case '5' -> new int[]{0b111, 0b100, 0b111, 0b001, 0b111};
            case '6' -> new int[]{0b111, 0b100, 0b111, 0b101, 0b111};
            case '7' -> new int[]{0b111, 0b001, 0b010, 0b010, 0b010};
            case '8' -> new int[]{0b111, 0b101, 0b111, 0b101, 0b111};
            case '9' -> new int[]{0b111, 0b101, 0b111, 0b001, 0b111};
            case '/' -> new int[]{0b001, 0b001, 0b010, 0b100, 0b100};
            default -> new int[]{0, 0, 0, 0, 0};
        };
    }

    private Path tilesRootDir() {
        return storageProperties.gisCacheDir().resolve("tiles");
    }

    private Optional<TileResponse> readCachedTile(String safeSource, int z, int x, int y) {
        Path base = tilesRootDir().resolve(safeSource).resolve(String.valueOf(z)).resolve(String.valueOf(x));
        Path png = base.resolve(y + ".png");
        if (Files.isRegularFile(png)) {
            return readBytes(png, MediaType.IMAGE_PNG);
        }
        Path jpg = base.resolve(y + ".jpg");
        if (Files.isRegularFile(jpg)) {
            return readBytes(jpg, MediaType.IMAGE_JPEG);
        }
        Path webp = base.resolve(y + ".webp");
        if (Files.isRegularFile(webp)) {
            return readBytes(webp, MEDIA_WEBP);
        }
        return Optional.empty();
    }

    private Optional<TileResponse> readBytes(Path file, MediaType mediaType) {
        try {
            byte[] data = Files.readAllBytes(file);
            if (data.length > 0) {
                return Optional.of(new TileResponse(data, mediaType, "HIT"));
            }
        } catch (IOException ex) {
            log.debug("Could not read cached tile {}: {}", file, ex.getMessage());
        }
        return Optional.empty();
    }

    private Optional<TileResponse> fetchAndCacheTile(BaseTileSourceDto source, String safeSource, int z, int x, int y) {
        String url = source.urlTemplate()
                .replace("{z}", String.valueOf(z))
                .replace("{x}", String.valueOf(x))
                .replace("{y}", String.valueOf(y))
                .replace("{s}", "a");
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", "TALOS-GIS/0.4")
                    .GET()
                    .build();
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200 || response.body() == null || response.body().length < 16) {
                return Optional.empty();
            }
            byte[] body = response.body();
            DetectedImage detected = detectImageType(body);
            if (detected == null) {
                return Optional.empty();
            }
            Path target = tilesRootDir()
                    .resolve(safeSource)
                    .resolve(String.valueOf(z))
                    .resolve(String.valueOf(x))
                    .resolve(y + "." + detected.ext());
            writeAtomically(target, body);
            return Optional.of(new TileResponse(body, detected.mediaType(), "MISS_CACHED"));
        } catch (Exception ex) {
            log.debug("Upstream tile fetch failed for {} ({}/{}/{}): {}", safeSource, z, x, y, ex.getMessage());
            return Optional.empty();
        }
    }

    private record DetectedImage(String ext, MediaType mediaType) {
    }

    private static DetectedImage detectImageType(byte[] data) {
        if (data.length >= 8
                && (data[0] & 0xFF) == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47) {
            return new DetectedImage("png", MediaType.IMAGE_PNG);
        }
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return new DetectedImage("jpg", MediaType.IMAGE_JPEG);
        }
        if (data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return new DetectedImage("webp", MEDIA_WEBP);
        }
        return null;
    }

    private static void validateNoZipSlip(Path baseDir, String rawName) {
        if (rawName.startsWith("/") || rawName.contains("..") || rawName.contains(":")) {
            throw new ValidationException("ZIP_SLIP_DETECTED", "Disallowed path in tile archive: " + rawName);
        }
        Path resolved = baseDir.resolve(rawName).normalize();
        if (!resolved.startsWith(baseDir)) {
            throw new ValidationException("ZIP_SLIP_DETECTED", "Archive entry escapes destination: " + rawName);
        }
    }

    private static void writeAtomically(Path target, byte[] data) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp." + System.nanoTime());
        Files.write(tmp, data);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
