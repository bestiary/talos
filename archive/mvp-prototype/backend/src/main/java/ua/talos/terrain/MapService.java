package ua.talos.terrain;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ua.talos.terrain.model.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class MapService {

    private final ObjectMapper mapper;
    private final Path mapsDir;
    private final Map<String, TerrainMap> maps = new ConcurrentHashMap<>();

    public MapService(ObjectMapper mapper, @Value("${talos.data-dir:../data}") String dataDir) {
        this.mapper = mapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
        this.mapsDir = Path.of(dataDir).toAbsolutePath().normalize().resolve("maps");
    }

    @PostConstruct
    public void loadFromDisk() throws IOException {
        Files.createDirectories(mapsDir);
        try (var stream = Files.list(mapsDir)) {
            stream.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
                try {
                    TerrainMap m = mapper.readValue(p.toFile(), TerrainMap.class);
                    if (m.getId() != null) maps.put(m.getId(), m);
                } catch (IOException ignored) {}
            });
        }
    }

    public boolean isEmpty() {
        return maps.isEmpty();
    }

    public List<TerrainMapSummary> listSummaries() {
        return maps.values().stream()
                .sorted(Comparator.comparing(TerrainMap::getName))
                .map(m -> new TerrainMapSummary(
                        m.getId(), m.getName(), m.getDescription(), m.getRegionType(),
                        m.getGridWidth(), m.getGridHeight(), m.getCellSizeM(),
                        m.getWidthM(), m.getHeightM(),
                        m.getBuildings().size(), m.getSensorTraps().size()
                )).toList();
    }

    public Optional<TerrainMap> getMap(String id) {
        return Optional.ofNullable(maps.get(id));
    }

    public TerrainMap saveMap(TerrainMap map) {
        if (map.getId() == null || map.getId().isBlank()) {
            map.setId("map-" + UUID.randomUUID().toString().substring(0, 8));
        }
        maps.put(map.getId(), map);
        persist(map);
        return map;
    }

    public void deleteMap(String id) {
        maps.remove(id);
        try {
            Files.deleteIfExists(mapsDir.resolve(id + ".json"));
        } catch (IOException ignored) {}
    }

    public TerrainMap generateMap(MapGenerateRequest req) {
        TerrainMap m = TerrainGenerator.generate(req);
        return saveMap(m);
    }

    public TerrainMap importGeoMap(GeoImportRequest req) {
        TerrainMap m = TerrainGenerator.importFromGeoData(req, mapper);
        return saveMap(m);
    }

    public synchronized TerrainMap applyBrush(String mapId, TerrainBrushRequest req) {
        TerrainMap map = maps.get(mapId);
        if (map == null) throw new NoSuchElementException("Map not found: " + mapId);

        int gw = map.getGridWidth();
        int gh = map.getGridHeight();
        double cs = map.getCellSizeM();
        double radius = Math.max(cs * 0.6, req.radiusM());
        double[] elev = map.getElevations();
        int[] surf = map.getSurfaces();

        int minX = (int) TerrainMath.clamp((req.worldX() - radius) / cs, 0, gw - 1);
        int maxX = (int) TerrainMath.clamp((req.worldX() + radius) / cs, 0, gw - 1);
        int minY = (int) TerrainMath.clamp((req.worldY() - radius) / cs, 0, gh - 1);
        int maxY = (int) TerrainMath.clamp((req.worldY() + radius) / cs, 0, gh - 1);

        double[] copyElev = "SMOOTH".equalsIgnoreCase(req.mode()) ? elev.clone() : null;

        for (int gy = minY; gy <= maxY; gy++) {
            for (int gx = minX; gx <= maxX; gx++) {
                double d = Math.hypot(gx * cs - req.worldX(), gy * cs - req.worldY());
                if (d > radius) continue;
                double falloff = 0.5 * (1.0 + Math.cos(Math.PI * d / radius));
                int idx = gy * gw + gx;
                switch (req.mode().toUpperCase()) {
                    case "RAISE" -> elev[idx] = Math.round((elev[idx] + req.strength() * falloff) * 10.0) / 10.0;
                    case "LOWER" -> elev[idx] = Math.round(Math.max(0.0, elev[idx] - req.strength() * falloff) * 10.0) / 10.0;
                    case "FLATTEN" -> elev[idx] = Math.round((elev[idx] + (req.targetElevation() - elev[idx]) * falloff * 0.6) * 10.0) / 10.0;
                    case "SMOOTH" -> {
                        double avg = 0;
                        int cnt = 0;
                        for (int dy = -1; dy <= 1; dy++) {
                            for (int dx = -1; dx <= 1; dx++) {
                                int nx = gx + dx, ny = gy + dy;
                                if (nx >= 0 && ny >= 0 && nx < gw && ny < gh) {
                                    avg += copyElev[ny * gw + nx];
                                    cnt++;
                                }
                            }
                        }
                        elev[idx] = Math.round((elev[idx] + (avg / cnt - elev[idx]) * falloff * 0.7) * 10.0) / 10.0;
                    }
                    case "SURFACE" -> surf[idx] = req.surfaceCode();
                }
            }
        }
        persist(map);
        return map;
    }

    public synchronized TerrainMap addBuilding(String mapId, BuildingFeature b) {
        TerrainMap map = maps.get(mapId);
        if (map == null) throw new NoSuchElementException("Map not found: " + mapId);
        if (b.getId() == null || b.getId().isBlank()) b.setId("bld-" + UUID.randomUUID().toString().substring(0, 6));
        map.getBuildings().add(b);
        persist(map);
        return map;
    }

    public synchronized TerrainMap deleteBuilding(String mapId, String buildingId) {
        TerrainMap map = maps.get(mapId);
        if (map == null) throw new NoSuchElementException("Map not found: " + mapId);
        map.getBuildings().removeIf(b -> Objects.equals(b.getId(), buildingId));
        persist(map);
        return map;
    }

    public synchronized TerrainMap addSensorTrap(String mapId, SensorTrapFeature trap) {
        TerrainMap map = maps.get(mapId);
        if (map == null) throw new NoSuchElementException("Map not found: " + mapId);
        if (trap.getId() == null || trap.getId().isBlank()) trap.setId("trap-" + UUID.randomUUID().toString().substring(0, 6));
        map.getSensorTraps().add(trap);
        persist(map);
        return map;
    }

    public synchronized TerrainMap deleteSensorTrap(String mapId, String trapId) {
        TerrainMap map = maps.get(mapId);
        if (map == null) throw new NoSuchElementException("Map not found: " + mapId);
        map.getSensorTraps().removeIf(t -> Objects.equals(t.getId(), trapId));
        persist(map);
        return map;
    }

    private void persist(TerrainMap map) {
        try {
            Files.createDirectories(mapsDir);
            mapper.writeValue(mapsDir.resolve(map.getId() + ".json").toFile(), map);
        } catch (IOException e) {
            throw new RuntimeException("Failed to persist map " + map.getId(), e);
        }
    }
}
