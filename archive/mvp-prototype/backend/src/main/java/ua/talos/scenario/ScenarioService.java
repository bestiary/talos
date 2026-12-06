package ua.talos.scenario;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ua.talos.scenario.model.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ScenarioService {

    private final ObjectMapper mapper;
    private final Path scenariosDir;
    private final Map<String, ScenarioDef> scenarios = new ConcurrentHashMap<>();

    public ScenarioService(ObjectMapper mapper, @Value("${talos.data-dir:../data}") String dataDir) {
        this.mapper = mapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
        this.scenariosDir = Path.of(dataDir).toAbsolutePath().normalize().resolve("scenarios");
    }

    @PostConstruct
    public void loadFromDisk() throws IOException {
        Files.createDirectories(scenariosDir);
        try (var stream = Files.list(scenariosDir)) {
            stream.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
                try {
                    ScenarioDef s = mapper.readValue(p.toFile(), ScenarioDef.class);
                    if (s.id() != null) scenarios.put(s.id(), s);
                } catch (IOException ignored) {}
            });
        }
    }

    public boolean isEmpty() {
        return scenarios.isEmpty();
    }

    public List<ScenarioDef> listScenarios() {
        return scenarios.values().stream()
                .sorted(Comparator.comparing(ScenarioDef::name))
                .toList();
    }

    public Optional<ScenarioDef> getScenario(String id) {
        return Optional.ofNullable(scenarios.get(id));
    }

    public ScenarioDef saveScenario(ScenarioDef s) {
        String id = (s.id() == null || s.id().isBlank()) ? "scen-" + UUID.randomUUID().toString().substring(0, 8) : s.id();
        ScenarioDef normalized = new ScenarioDef(
                id,
                s.name(),
                s.description(),
                s.mode() != null ? s.mode() : "COMBINED_ARMS",
                s.mapId(),
                s.timeOfDayHours(),
                s.weather() != null ? s.weather() : WeatherType.CLEAR,
                s.placements() != null ? List.copyOf(s.placements()) : List.of(),
                s.graphics() != null ? List.copyOf(s.graphics()) : List.of()
        );
        scenarios.put(id, normalized);
        persist(normalized);
        return normalized;
    }

    public void deleteScenario(String id) {
        scenarios.remove(id);
        try {
            Files.deleteIfExists(scenariosDir.resolve(id + ".json"));
        } catch (IOException ignored) {}
    }

    private void persist(ScenarioDef s) {
        try {
            Files.createDirectories(scenariosDir);
            mapper.writeValue(scenariosDir.resolve(s.id() + ".json").toFile(), s);
        } catch (IOException e) {
            throw new RuntimeException("Failed to persist scenario " + s.id(), e);
        }
    }
}
