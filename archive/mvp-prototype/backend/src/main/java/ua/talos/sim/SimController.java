package ua.talos.sim;

import org.springframework.web.bind.annotation.*;
import ua.talos.scenario.model.TacticalGraphic;
import ua.talos.scenario.model.UnitPlacement;
import ua.talos.scenario.model.WeatherType;
import ua.talos.sim.model.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sim")
public class SimController {

    private final SimulationEngine engine;

    public SimController(SimulationEngine engine) {
        this.engine = engine;
    }

    public record GroupOrderRequest(List<String> entityIds, SimOrder order, String role) {}
    public record EnvironmentRequest(Double timeOfDayHours, WeatherType weather) {}
    public record SpeedRequest(double timeScale) {}

    @GetMapping("/state")
    public SimStateView getState(@RequestParam(defaultValue = "EXCON") String role) {
        return engine.buildStateView(role);
    }

    @PostMapping("/load/{scenarioId}")
    public SimStateView loadScenario(@PathVariable String scenarioId, @RequestParam(defaultValue = "EXCON") String role) {
        engine.loadScenario(scenarioId);
        return engine.buildStateView(role);
    }

    @PostMapping("/start")
    public Map<String, Object> start() {
        engine.setRunning(true);
        return Map.of("running", true);
    }

    @PostMapping("/pause")
    public Map<String, Object> pause() {
        engine.setRunning(false);
        return Map.of("running", false);
    }

    @PostMapping("/speed")
    public Map<String, Object> setSpeed(@RequestBody SpeedRequest req) {
        engine.setTimeScale(req.timeScale());
        return Map.of("timeScale", req.timeScale());
    }

    @PostMapping("/environment")
    public Map<String, Object> setEnvironment(@RequestBody EnvironmentRequest req) {
        engine.setEnvironment(req.timeOfDayHours(), req.weather());
        return Map.of("ok", true);
    }

    @PostMapping("/orders")
    public Map<String, Object> issueOrder(@RequestBody GroupOrderRequest req) {
        engine.issueGroupOrder(req.entityIds(), req.order(), req.role() != null ? req.role() : "EXCON");
        return Map.of("ok", true);
    }

    @PostMapping("/entities")
    public SimEntity spawnEntity(@RequestBody UnitPlacement placement) {
        return engine.spawnLiveEntity(placement);
    }

    @DeleteMapping("/entities/{id}")
    public void deleteEntity(@PathVariable String id) {
        engine.removeEntity(id);
    }

    @PostMapping("/entities/{id}/resupply")
    public void resupply(@PathVariable String id) {
        engine.healAndResupply(id);
    }

    @PostMapping("/graphics")
    public TacticalGraphic addGraphic(@RequestBody TacticalGraphic g) {
        return engine.addGraphic(g);
    }

    @DeleteMapping("/graphics/{id}")
    public void deleteGraphic(@PathVariable String id) {
        engine.deleteGraphic(id);
    }

    @GetMapping("/aar")
    public Map<String, Object> getAar() {
        return Map.of(
                "scenarioId", engine.getActiveScenarioId() != null ? engine.getActiveScenarioId() : "",
                "mapId", engine.getActiveMapId() != null ? engine.getActiveMapId() : "",
                "snapshots", engine.getAarSnapshots(),
                "logs", engine.getAarLogs()
        );
    }
}
