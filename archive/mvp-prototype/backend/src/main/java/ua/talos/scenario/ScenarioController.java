package ua.talos.scenario;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ua.talos.scenario.model.ScenarioDef;

import java.util.List;

@RestController
@RequestMapping("/api/scenarios")
public class ScenarioController {

    private final ScenarioService scenarioService;

    public ScenarioController(ScenarioService scenarioService) {
        this.scenarioService = scenarioService;
    }

    @GetMapping
    public List<ScenarioDef> list() {
        return scenarioService.listScenarios();
    }

    @GetMapping("/{id}")
    public ScenarioDef get(@PathVariable String id) {
        return scenarioService.getScenario(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scenario not found"));
    }

    @PostMapping
    public ScenarioDef save(@RequestBody ScenarioDef scenario) {
        return scenarioService.saveScenario(scenario);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable String id) {
        scenarioService.deleteScenario(id);
    }
}
