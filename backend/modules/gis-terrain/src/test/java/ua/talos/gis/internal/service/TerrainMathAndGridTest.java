package ua.talos.gis.internal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.talos.catalog.api.MapObjectCategory;
import ua.talos.catalog.api.MapObjectPhysics;
import ua.talos.catalog.api.MapObjectTemplateDto;
import ua.talos.catalog.api.MobilityDomain;
import ua.talos.catalog.api.PassabilityType;
import ua.talos.catalog.api.VectorStyle;
import ua.talos.gis.api.HeightmapGridDto;
import ua.talos.gis.api.LosBlockingReason;
import ua.talos.gis.api.LosResultDto;
import ua.talos.gis.api.MapObjectDto;
import ua.talos.gis.api.MapScalePreset;
import ua.talos.gis.api.MapStatus;
import ua.talos.gis.api.MapSurfacePatchDto;
import ua.talos.gis.api.PathResultDto;
import ua.talos.gis.api.RadioHorizonResultDto;
import ua.talos.gis.api.SurfaceType;
import ua.talos.gis.api.TerrainBrushOp;
import ua.talos.gis.api.TerrainMapDto;
import ua.talos.gis.api.ViewshedResultDto;
import ua.talos.shared.api.StorageProperties;
import ua.talos.shared.api.ValidationException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class TerrainMathAndGridTest {

    @Test
    void decodesAndEncodesTerrariumRgbElevationsAndUtmSrid() {
        // Exact formula: (R * 256 + G + B / 256.0) - 32768.0
        assertThat(GeoMath.decodeTerrariumRgb(128, 0, 0)).isCloseTo(0.0, within(1e-6));
        assertThat(GeoMath.decodeTerrariumRgb(129, 44, 128)).isCloseTo(300.5, within(1e-6));
        assertThat(GeoMath.decodeTerrariumRgb(127, 105, 128)).isCloseTo(-150.5, within(1e-6));

        int hoverlaRgb = GeoMath.encodeTerrariumRgb(2061.25);
        assertThat(GeoMath.decodeTerrariumArgb(hoverlaRgb)).isCloseTo(2061.25, within(0.01));

        // Yavoriv, Ukraine -> UTM 34N (EPSG:32634)
        assertThat(GeoMath.computeUtmSrid(23.52, 50.01)).isEqualTo(32634);
        // Buenos Aires -> UTM 21S (EPSG:32721)
        assertThat(GeoMath.computeUtmSrid(-58.38, -34.60)).isEqualTo(32721);
    }

    @Test
    void performsAccurateBilinearElevationInterpolation() {
        // 3x3 grid (row 0 = North/maxLat, row 2 = South/minLat)
        float[] elev = {
                100f, 150f, 200f,
                200f, 250f, 300f,
                300f, 350f, 400f
        };
        TerrainGridStore.LoadedHeightGrid grid = new TerrainGridStore.LoadedHeightGrid(
                UUID.randomUUID(), 3, 3,
                23.0, 50.0, 24.0, 51.0,
                70_000, 111_000, 100, 400, elev
        );

        assertThat(grid.sample(23.0, 51.0)).isCloseTo(100.0, within(1e-4)); // NW corner
        assertThat(grid.sample(24.0, 51.0)).isCloseTo(200.0, within(1e-4)); // NE corner
        assertThat(grid.sample(23.0, 50.0)).isCloseTo(300.0, within(1e-4)); // SW corner
        assertThat(grid.sample(24.0, 50.0)).isCloseTo(400.0, within(1e-4)); // SE corner
        assertThat(grid.sample(23.5, 50.5)).isCloseTo(250.0, within(1e-4)); // exact center
        assertThat(grid.sample(23.25, 50.75)).isCloseTo(175.0, within(1e-4)); // bilinear interior
    }

    @Test
    void computes3dLosAcrossFlatHillBuildingAndEarthCurvature() {
        // 1. Flat 4 km x 4 km map at 200m
        TerrainGridStore.LoadedHeightGrid flatGrid = makeFlatGrid(65, 65, 23.50, 50.00, 23.56, 50.04, 200f);
        LosResultDto clearLos = TerrainMathService.computeLosCore(
                flatGrid, List.of(), Map.of(), List.of(),
                23.51, 50.02, 2.0,
                23.55, 50.02, 2.0,
                60
        );
        assertThat(clearLos.visible()).isTrue();
        assertThat(clearLos.blockingReason()).isEqualTo(LosBlockingReason.NONE);
        assertThat(clearLos.blockingPoint()).isNull();
        assertThat(clearLos.profile()).hasSize(61);

        // 2. Raise a 90m hill directly in the middle -> TERRAIN blocked
        float[] hillElev = TerrainGridStore.applyBrushToGrid(
                flatGrid, TerrainBrushOp.RAISE, 23.53, 50.02, 350.0, 90.0, null, null, null
        );
        TerrainGridStore.LoadedHeightGrid hillGrid = withElevations(flatGrid, hillElev);
        LosResultDto hillBlocked = TerrainMathService.computeLosCore(
                hillGrid, List.of(), Map.of(), List.of(),
                23.51, 50.02, 2.0,
                23.55, 50.02, 2.0,
                80
        );
        assertThat(hillBlocked.visible()).isFalse();
        assertThat(hillBlocked.blockingReason()).isEqualTo(LosBlockingReason.TERRAIN);
        assertThat(hillBlocked.blockingPoint()).isNotNull();
        assertThat(hillBlocked.blockingPoint().elevationM()).isGreaterThan(202.0);
        assertThat(hillBlocked.profile().stream().mapToDouble(p -> p.terrainM()).max().orElse(0.0)).isGreaterThan(280.0);

        // 3. Building 3D hitbox placed on flat ray -> OBJECT blocked
        UUID bldgTplId = UUID.randomUUID();
        MapObjectTemplateDto bldgTpl = new MapObjectTemplateDto(
                bldgTplId, "BLDG-TEST", "Тестова будівля", null, MapObjectCategory.BUILDING,
                null, VectorStyle.defaultStyle(), null, null,
                new MapObjectPhysics(15.0, 40.0, 40.0, true, 1.0, PassabilityType.IMPASSABLE,
                        0.7, 30, 400, true, 0, 10, List.of()),
                List.of(), "test", Instant.now(), Instant.now()
        );
        UUID bldgId = UUID.randomUUID();
        MapObjectDto bldgObj = new MapObjectDto(
                bldgId, flatGrid.mapId(), bldgTplId, "Ангар-Блокер", "MANUAL", null,
                23.53, 50.02, 200.0, 0.0, 1.0, null, null, null, Map.of(), null, Instant.now(), Instant.now()
        );
        LosResultDto objectBlocked = TerrainMathService.computeLosCore(
                flatGrid, List.of(bldgObj), Map.of(bldgTplId, bldgTpl), List.of(),
                23.51, 50.02, 2.0,
                23.55, 50.02, 2.0,
                80
        );
        assertThat(objectBlocked.visible()).isFalse();
        assertThat(objectBlocked.blockingReason()).isEqualTo(LosBlockingReason.OBJECT);
        assertThat(objectBlocked.blockingObjectId()).isEqualTo(bldgId);
        assertThat(objectBlocked.blockingObjectName()).isEqualTo("Ангар-Блокер");

        // 4. Long 60 km flat sea-level ray -> blocked by 4/3 Earth curvature (~53 m drop at midpoint)
        // At lat 50.0, 1 deg lon ~= 71.55 km, so 0.84 deg lon ~= 60.1 km
        TerrainGridStore.LoadedHeightGrid longSeaGrid = makeFlatGrid(65, 65, 23.0, 49.8, 24.0, 50.2, 0f);
        LosResultDto curvBlocked = TerrainMathService.computeLosCore(
                longSeaGrid, List.of(), Map.of(), List.of(),
                23.08, 50.0, 10.0,
                23.92, 50.0, 10.0,
                100
        );
        assertThat(curvBlocked.distanceM()).isGreaterThan(58_000.0);
        assertThat(curvBlocked.earthCurvatureDropMaxM()).isBetween(50.0, 58.0);
        assertThat(curvBlocked.visible()).isFalse();
        assertThat(curvBlocked.blockingReason()).isEqualTo(LosBlockingReason.CURVATURE);

        // Raising antennas to 80m clears the ~53m curvature drop
        LosResultDto curvCleared = TerrainMathService.computeLosCore(
                longSeaGrid, List.of(), Map.of(), List.of(),
                23.08, 50.0, 80.0,
                23.92, 50.0, 80.0,
                100
        );
        assertThat(curvCleared.visible()).isTrue();
        assertThat(curvCleared.blockingReason()).isEqualTo(LosBlockingReason.NONE);

        // 5. Radio horizon & Viewshed sanity checks
        RadioHorizonResultDto rfClear = TerrainMathService.computeRadioHorizonCore(
                flatGrid, List.of(), Map.of(), List.of(),
                23.51, 50.02, 25.0,
                23.53, 50.02, 25.0,
                150.0
        );
        assertThat(rfClear.losVisible()).isTrue();
        assertThat(rfClear.linkClear()).isTrue();
        assertThat(rfClear.radioHorizonM()).isGreaterThan(35_000.0);

        ViewshedResultDto vs = TerrainMathService.computeViewshedCore(
                flatGrid, List.of(), Map.of(), List.of(),
                23.53, 50.02, 10.0, 2.0, 1200.0, 36, 10
        );
        assertThat(vs.totalCellCount()).isEqualTo(360);
        assertThat(vs.visiblePercent()).isGreaterThan(80.0);
        assertThat(vs.visibleGeojson()).containsEntry("type", "FeatureCollection");
    }

    @Test
    void computesTerrainAwareAStarAroundMinefieldsAcrossBridgeAndDirectUavFlight() {
        TerrainGridStore.LoadedHeightGrid flatGrid = makeFlatGrid(65, 65, 23.48, 49.98, 23.56, 50.04, 280f);
        UUID mapId = flatGrid.mapId();
        Instant now = Instant.now();

        // River spanning West-East across middle of map
        MapSurfacePatchDto river = new MapSurfacePatchDto(
                UUID.randomUUID(), mapId, "Річка", SurfaceType.WATER,
                polygon(List.of(
                        List.of(23.48, 50.008), List.of(23.56, 50.008),
                        List.of(23.56, 50.011), List.of(23.48, 50.011),
                        List.of(23.48, 50.008)
                )),
                Map.of(), now, now
        );

        // Minefield sitting north of river directly between bridge and north target
        MapSurfacePatchDto minefield = new MapSurfacePatchDto(
                UUID.randomUUID(), mapId, "Мінне поле", SurfaceType.MINEFIELD,
                polygon(List.of(
                        List.of(23.510, 50.016), List.of(23.530, 50.016),
                        List.of(23.530, 50.024), List.of(23.510, 50.024),
                        List.of(23.510, 50.016)
                )),
                Map.of(), now, now
        );

        UUID bridgeTplId = UUID.randomUUID();
        MapObjectTemplateDto bridgeTpl = new MapObjectTemplateDto(
                bridgeTplId, "BRIDGE-60T", "Міст 60т", null, MapObjectCategory.BRIDGE,
                null, VectorStyle.defaultStyle(), null, null,
                new MapObjectPhysics(2.5, 12.0, 60.0, false, 0.1, PassabilityType.BRIDGE_LOAD,
                        0.2, 100, 1000, true, 60.0, 0, List.of()),
                List.of(), "test", now, now
        );
        MapObjectDto bridgeObj = new MapObjectDto(
                UUID.randomUUID(), mapId, bridgeTplId, "Міст Центральний", "MANUAL", null,
                23.520, 50.0095, 280.0, 0.0, 1.0, null, null, null, Map.of(), null, now, now
        );

        // 1. Without bridge: non-amphibious wheeled vehicle cannot cross river
        PathResultDto blockedByRiver = TerrainMathService.computePathCore(
                flatGrid, List.of(), Map.of(), List.of(river, minefield),
                23.520, 49.995, 23.520, 50.032,
                MobilityDomain.WHEELED, 25.0, 18.0, false, true
        );
        assertThat(blockedByRiver.reachable()).isFalse();

        // 2. With 60t bridge: 18t wheeled vehicle crosses bridge AND detours around minefield!
        PathResultDto viaBridgeAroundMines = TerrainMathService.computePathCore(
                flatGrid, List.of(bridgeObj), Map.of(bridgeTplId, bridgeTpl), List.of(river, minefield),
                23.520, 49.995, 23.520, 50.032,
                MobilityDomain.WHEELED, 25.0, 18.0, false, true
        );
        assertThat(viaBridgeAroundMines.reachable()).isTrue();
        assertThat(viaBridgeAroundMines.crossesMinefield()).isFalse();
        assertThat(viaBridgeAroundMines.usedBridgeNames()).contains("Міст Центральний");
        assertThat(viaBridgeAroundMines.waypoints().size()).isGreaterThanOrEqualTo(3);

        // 3. Overweight 75t vehicle cannot use 60t bridge
        PathResultDto tooHeavy = TerrainMathService.computePathCore(
                flatGrid, List.of(bridgeObj), Map.of(bridgeTplId, bridgeTpl), List.of(river),
                23.520, 49.995, 23.520, 50.032,
                MobilityDomain.TRACKED, 30.0, 75.0, false, true
        );
        assertThat(tooHeavy.reachable()).isFalse();

        // 4. Amphibious vehicle swims across river even without bridge
        PathResultDto amphibiousRoute = TerrainMathService.computePathCore(
                flatGrid, List.of(), Map.of(), List.of(river, minefield),
                23.520, 49.995, 23.520, 50.032,
                MobilityDomain.AMPHIBIOUS, 32.0, 14.0, true, true
        );
        assertThat(amphibiousRoute.reachable()).isTrue();
        assertThat(amphibiousRoute.crossesMinefield()).isFalse();

        // 5. UAV flies directly over river & minefield
        PathResultDto uavFlight = TerrainMathService.computePathCore(
                flatGrid, List.of(), Map.of(), List.of(river, minefield),
                23.520, 49.995, 23.520, 50.032,
                MobilityDomain.UAV_MULTIROTOR, 90.0, 0.005, false, true
        );
        assertThat(uavFlight.reachable()).isTrue();
        assertThat(uavFlight.crossesMinefield()).isFalse();
        assertThat(uavFlight.usedBridgeNames()).isEmpty();
        assertThat(uavFlight.waypoints().get(0).elevationM()).isGreaterThan(340.0);
    }

    @Test
    void sculptsTerrainWithRaiseAndLinearTrenchBrushes() {
        TerrainGridStore.LoadedHeightGrid flat = makeFlatGrid(65, 65, 23.50, 50.00, 23.54, 50.03, 300f);

        // RAISE brush at center
        float[] raised = TerrainGridStore.applyBrushToGrid(
                flat, TerrainBrushOp.RAISE, 23.52, 50.015, 250.0, 25.0, null, null, null
        );
        TerrainGridStore.LoadedHeightGrid raisedGrid = withElevations(flat, raised);
        assertThat(raisedGrid.sample(23.52, 50.015)).isCloseTo(325.0, within(1.5));
        assertThat(raisedGrid.sample(23.501, 50.001)).isCloseTo(300.0, within(0.1));

        // Linear TRENCH brush from (23.51, 50.015) to (23.53, 50.015)
        float[] trenched = TerrainGridStore.applyBrushToGrid(
                flat, TerrainBrushOp.TRENCH, 23.51, 50.015, 120.0, 4.0, null, 23.53, 50.015
        );
        TerrainGridStore.LoadedHeightGrid trenchGrid = withElevations(flat, trenched);
        assertThat(trenchGrid.sample(23.515, 50.015)).isLessThan(297.0);
        assertThat(trenchGrid.sample(23.525, 50.015)).isLessThan(297.0);
        assertThat(trenchGrid.sample(23.520, 50.025)).isCloseTo(300.0, within(0.1));
    }

    @Test
    void generatesValidOfflineFallbackPngAndProtectsArchiveImportAgainstZipSlip(@TempDir Path tempDir) throws Exception {
        byte[] fallback = TileProxyService.generateOfflineFallbackTilePng("esri-satellite", 12, 2314, 1388);
        assertThat(fallback.length).isGreaterThan(200);
        assertThat(fallback[0]).isEqualTo((byte) 0x89);
        assertThat(fallback[1]).isEqualTo((byte) 0x50);
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(fallback));
        assertThat(img.getWidth()).isEqualTo(256);
        assertThat(img.getHeight()).isEqualTo(256);

        TileProxyService proxy = new TileProxyService(null, new StorageProperties(tempDir));

        // Valid archive imports cleanly
        ByteArrayOutputStream validZip = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(validZip, StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry("10/578/347.png"));
            zos.write(fallback);
            zos.closeEntry();
        }
        TileProxyService.TileArchiveImportReport report = proxy.importTileArchive("custom-offline", validZip.toByteArray());
        assertThat(report.tilesImported()).isEqualTo(1);
        assertThat(report.minZoom()).isEqualTo(10);
        assertThat(report.maxZoom()).isEqualTo(10);

        // Zip Slip rejected
        ByteArrayOutputStream evilZip = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(evilZip, StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry("../../escape.png"));
            zos.write(fallback);
            zos.closeEntry();
        }
        assertThatThrownBy(() -> proxy.importTileArchive("custom-offline", evilZip.toByteArray()))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Disallowed path");
    }

    @Test
    void importsManualDemFromEsriAsciiJsonAndUncompressedGeoTiff(@TempDir Path tempDir) {
        TerrainGridStore store = new TerrainGridStore(new StorageProperties(tempDir), new ObjectMapper());
        UUID mapId = UUID.randomUUID();
        Instant now = Instant.now();
        TerrainMapDto dummyMap = new TerrainMapDto(
                mapId, "DEM Test", null, MapScalePreset.MICRO_TACTICAL,
                23.50, 50.00, 23.52, 50.02, 23.51, 50.01, 32634,
                1430.0, 2224.0, 33, 33, 69.5, 100.0, 200.0,
                Map.of(), MapStatus.READY, 100, "OK", 0, 0, "test", now, now
        );

        // 1. Esri ASCII Grid (.asc)
        String asc = """
                ncols 3
                nrows 3
                xllcorner 23.50
                yllcorner 50.00
                cellsize 0.01
                NODATA_value -9999
                100 120 140
                150 180 210
                200 220 250
                """;
        TerrainGridStore.SavedGridResult ascRes = store.importDemFile(dummyMap, "lidar.asc", asc.getBytes(StandardCharsets.UTF_8));
        assertThat(ascRes.minElevationM()).isCloseTo(100.0, within(0.5));
        assertThat(ascRes.maxElevationM()).isCloseTo(250.0, within(0.5));
        assertThat(ascRes.cols()).isEqualTo(33);
        HeightmapGridDto lod1 = store.loadHeightmapLod(dummyMap, 1);
        assertThat(lod1.lod()).isEqualTo(1);
        assertThat(lod1.elevations().length).isEqualTo(lod1.cols() * lod1.rows());

        // 2. JSON height grid
        String jsonDem = """
                {"cols": 2, "rows": 2, "elevations": [310.0, 320.0, 330.0, 340.0]}
                """;
        TerrainGridStore.SavedGridResult jsonRes = store.importDemFile(dummyMap, "custom.json", jsonDem.getBytes(StandardCharsets.UTF_8));
        assertThat(jsonRes.minElevationM()).isCloseTo(310.0, within(0.5));
        assertThat(jsonRes.maxElevationM()).isCloseTo(340.0, within(0.5));

        // 3. Minimal uncompressed 32-bit float GeoTIFF (.tif) 2x2
        byte[] tiff = buildMinimalFloat32Tiff(2, 2, new float[]{400f, 420f, 440f, 480f});
        TerrainGridStore.SavedGridResult tiffRes = store.importDemFile(dummyMap, "dem.tif", tiff);
        assertThat(tiffRes.minElevationM()).isCloseTo(400.0, within(0.5));
        assertThat(tiffRes.maxElevationM()).isCloseTo(480.0, within(0.5));
    }

    private static byte[] buildMinimalFloat32Tiff(int width, int height, float[] pixels) {
        int numEntries = 7;
        int ifdOffset = 8;
        int stripOffset = ifdOffset + 2 + numEntries * 12 + 4;
        int stripBytes = pixels.length * 4;
        ByteBuffer buf = ByteBuffer.allocate(stripOffset + stripBytes).order(ByteOrder.LITTLE_ENDIAN);
        buf.put((byte) 'I').put((byte) 'I'); // little-endian
        buf.putShort((short) 42);
        buf.putInt(ifdOffset);
        buf.putShort((short) numEntries);
        // Tag 256: ImageWidth
        putTiffEntry(buf, 256, 4, 1, width);
        // Tag 257: ImageLength
        putTiffEntry(buf, 257, 4, 1, height);
        // Tag 258: BitsPerSample = 32
        putTiffEntry(buf, 258, 3, 1, 32);
        // Tag 259: Compression = 1 (none)
        putTiffEntry(buf, 259, 3, 1, 1);
        // Tag 273: StripOffsets
        putTiffEntry(buf, 273, 4, 1, stripOffset);
        // Tag 279: StripByteCounts
        putTiffEntry(buf, 279, 4, 1, stripBytes);
        // Tag 339: SampleFormat = 3 (IEEE float)
        putTiffEntry(buf, 339, 3, 1, 3);
        buf.putInt(0); // next IFD = 0
        for (float p : pixels) {
            buf.putFloat(p);
        }
        return buf.array();
    }

    private static void putTiffEntry(ByteBuffer buf, int tag, int type, int count, int value) {
        buf.putShort((short) tag);
        buf.putShort((short) type);
        buf.putInt(count);
        if (type == 3 && count == 1) {
            buf.putShort((short) value);
            buf.putShort((short) 0);
        } else {
            buf.putInt(value);
        }
    }

    private static TerrainGridStore.LoadedHeightGrid makeFlatGrid(
            int cols, int rows, double minLon, double minLat, double maxLon, double maxLat, float elevM
    ) {
        float[] elev = new float[cols * rows];
        Arrays.fill(elev, elevM);
        double cLat = 0.5 * (minLat + maxLat);
        double cLon = 0.5 * (minLon + maxLon);
        double widthM = GeoMath.haversineDistanceM(minLon, cLat, maxLon, cLat);
        double heightM = GeoMath.haversineDistanceM(cLon, minLat, cLon, maxLat);
        return new TerrainGridStore.LoadedHeightGrid(
                UUID.randomUUID(), cols, rows, minLon, minLat, maxLon, maxLat, widthM, heightM, elevM, elevM, elev
        );
    }

    private static TerrainGridStore.LoadedHeightGrid withElevations(TerrainGridStore.LoadedHeightGrid base, float[] elev) {
        float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
        for (float v : elev) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        return new TerrainGridStore.LoadedHeightGrid(
                base.mapId(), base.cols(), base.rows(),
                base.minLon(), base.minLat(), base.maxLon(), base.maxLat(),
                base.widthM(), base.heightM(), min, max, elev
        );
    }

    private static Map<String, Object> polygon(List<List<Double>> ring) {
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("type", "Polygon");
        g.put("coordinates", List.of(ring));
        return g;
    }
}
