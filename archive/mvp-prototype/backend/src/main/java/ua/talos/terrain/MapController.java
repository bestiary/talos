package ua.talos.terrain;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ua.talos.terrain.model.*;

import java.util.List;

@RestController
@RequestMapping("/api/maps")
public class MapController {

    private final MapService mapService;

    public MapController(MapService mapService) {
        this.mapService = mapService;
    }

    @GetMapping
    public List<TerrainMapSummary> listMaps() {
        return mapService.listSummaries();
    }

    @GetMapping("/{id}")
    public TerrainMap getMap(@PathVariable String id) {
        return mapService.getMap(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Map not found"));
    }

    @PostMapping
    public TerrainMap saveMap(@RequestBody TerrainMap map) {
        return mapService.saveMap(map);
    }

    @PostMapping("/generate")
    public TerrainMap generateMap(@RequestBody MapGenerateRequest req) {
        return mapService.generateMap(req);
    }

    @PostMapping("/import-geo")
    public TerrainMap importGeo(@RequestBody GeoImportRequest req) {
        return mapService.importGeoMap(req);
    }

    @PostMapping("/{id}/brush")
    public TerrainMap applyBrush(@PathVariable String id, @RequestBody TerrainBrushRequest req) {
        return mapService.applyBrush(id, req);
    }

    @PostMapping("/{id}/buildings")
    public TerrainMap addBuilding(@PathVariable String id, @RequestBody BuildingFeature building) {
        return mapService.addBuilding(id, building);
    }

    @DeleteMapping("/{id}/buildings/{buildingId}")
    public TerrainMap deleteBuilding(@PathVariable String id, @PathVariable String buildingId) {
        return mapService.deleteBuilding(id, buildingId);
    }

    @PostMapping("/{id}/traps")
    public TerrainMap addTrap(@PathVariable String id, @RequestBody SensorTrapFeature trap) {
        return mapService.addSensorTrap(id, trap);
    }

    @DeleteMapping("/{id}/traps/{trapId}")
    public TerrainMap deleteTrap(@PathVariable String id, @PathVariable String trapId) {
        return mapService.deleteSensorTrap(id, trapId);
    }

    @DeleteMapping("/{id}")
    public void deleteMap(@PathVariable String id) {
        mapService.deleteMap(id);
    }

    @GetMapping("/{id}/los")
    public LosResult checkLos(
            @PathVariable String id,
            @RequestParam double x1, @RequestParam double y1, @RequestParam(defaultValue = "2.0") double h1,
            @RequestParam double x2, @RequestParam double y2, @RequestParam(defaultValue = "2.0") double h2
    ) {
        TerrainMap map = getMap(id);
        return TerrainMath.checkLineOfSight(map, x1, y1, h1, x2, y2, h2);
    }

    @GetMapping("/{id}/viewshed")
    public ViewshedResult computeViewshed(
            @PathVariable String id,
            @RequestParam double x,
            @RequestParam double y,
            @RequestParam(defaultValue = "2.5") double height,
            @RequestParam(defaultValue = "1800") double range,
            @RequestParam(defaultValue = "2.0") double targetHeight
    ) {
        TerrainMap map = getMap(id);
        return TerrainMath.computeViewshed(map, x, y, height, range, targetHeight);
    }
}
