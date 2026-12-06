package ua.talos.catalog;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ua.talos.catalog.model.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CatalogService {

    private final ObjectMapper mapper;
    private final Path catalogDir;

    private final Map<String, WeaponDef> weapons = new ConcurrentHashMap<>();
    private final Map<String, SensorDef> sensors = new ConcurrentHashMap<>();
    private final Map<String, EwDef> ewSystems = new ConcurrentHashMap<>();
    private final Map<String, UnitTemplate> templates = new ConcurrentHashMap<>();

    public CatalogService(ObjectMapper mapper, @Value("${talos.data-dir:../data}") String dataDir) {
        this.mapper = mapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
        this.catalogDir = Path.of(dataDir).toAbsolutePath().normalize().resolve("catalog");
    }

    @PostConstruct
    public void loadFromDisk() throws IOException {
        Files.createDirectories(catalogDir);
        loadMap(catalogDir.resolve("weapons.json"), new TypeReference<List<WeaponDef>>() {}, weapons, WeaponDef::id);
        loadMap(catalogDir.resolve("sensors.json"), new TypeReference<List<SensorDef>>() {}, sensors, SensorDef::id);
        loadMap(catalogDir.resolve("ew.json"), new TypeReference<List<EwDef>>() {}, ewSystems, EwDef::id);
        loadMap(catalogDir.resolve("templates.json"), new TypeReference<List<UnitTemplate>>() {}, templates, UnitTemplate::id);
    }

    private <T> void loadMap(Path file, TypeReference<List<T>> typeRef, Map<String, T> target, java.util.function.Function<T, String> idFn) throws IOException {
        if (Files.exists(file)) {
            List<T> items = mapper.readValue(file.toFile(), typeRef);
            for (T item : items) {
                target.put(idFn.apply(item), item);
            }
        }
    }

    private synchronized void persistAll() {
        try {
            Files.createDirectories(catalogDir);
            mapper.writeValue(catalogDir.resolve("weapons.json").toFile(), getAllWeapons());
            mapper.writeValue(catalogDir.resolve("sensors.json").toFile(), getAllSensors());
            mapper.writeValue(catalogDir.resolve("ew.json").toFile(), getAllEw());
            mapper.writeValue(catalogDir.resolve("templates.json").toFile(), getAllTemplates());
        } catch (IOException e) {
            throw new RuntimeException("Failed to persist catalog data", e);
        }
    }

    public boolean isEmpty() {
        return weapons.isEmpty() && templates.isEmpty();
    }

    public CatalogBundle getBundle() {
        return new CatalogBundle(getAllWeapons(), getAllSensors(), getAllEw(), getAllTemplates());
    }

    public CatalogBundle importBundle(CatalogBundle bundle, boolean replaceExisting) {
        if (replaceExisting) {
            weapons.clear();
            sensors.clear();
            ewSystems.clear();
            templates.clear();
        }
        if (bundle.weapons() != null) bundle.weapons().forEach(w -> weapons.put(w.id(), w));
        if (bundle.sensors() != null) bundle.sensors().forEach(s -> sensors.put(s.id(), s));
        if (bundle.ewSystems() != null) bundle.ewSystems().forEach(e -> ewSystems.put(e.id(), e));
        if (bundle.templates() != null) bundle.templates().forEach(t -> templates.put(t.id(), t));
        persistAll();
        return getBundle();
    }

    // Weapons
    public List<WeaponDef> getAllWeapons() {
        return weapons.values().stream().sorted(Comparator.comparing(WeaponDef::name)).toList();
    }

    public Optional<WeaponDef> getWeapon(String id) {
        return Optional.ofNullable(weapons.get(id));
    }

    public WeaponDef saveWeapon(WeaponDef weapon) {
        String id = (weapon.id() == null || weapon.id().isBlank()) ? "wpn-" + UUID.randomUUID().toString().substring(0, 8) : weapon.id();
        WeaponDef normalized = new WeaponDef(
                id, weapon.name(), weapon.category(), weapon.caliberMm(), weapon.minRangeM(),
                weapon.effectiveRangeM(), weapon.maxRangeM(), weapon.penetrationMm(), weapon.heDamage(),
                weapon.splashRadiusM(), weapon.suppressionPower(), weapon.rateOfFireRpm(),
                weapon.projectileSpeedMs(), weapon.accuracyCepM(), weapon.defaultAmmo(),
                weapon.guided(), weapon.antiAir(), weapon.description()
        );
        weapons.put(id, normalized);
        persistAll();
        return normalized;
    }

    public void deleteWeapon(String id) {
        weapons.remove(id);
        persistAll();
    }

    // Sensors
    public List<SensorDef> getAllSensors() {
        return sensors.values().stream().sorted(Comparator.comparing(SensorDef::name)).toList();
    }

    public Optional<SensorDef> getSensor(String id) {
        return Optional.ofNullable(sensors.get(id));
    }

    public SensorDef saveSensor(SensorDef sensor) {
        String id = (sensor.id() == null || sensor.id().isBlank()) ? "sns-" + UUID.randomUUID().toString().substring(0, 8) : sensor.id();
        SensorDef normalized = new SensorDef(
                id, sensor.name(), sensor.type(), sensor.maxRangeM(), sensor.fovDeg(),
                sensor.detectionPower(), sensor.nightEfficiency(), sensor.foliagePenetration(),
                sensor.detectsThermal(), sensor.detectsFootprints(), sensor.description()
        );
        sensors.put(id, normalized);
        persistAll();
        return normalized;
    }

    public void deleteSensor(String id) {
        sensors.remove(id);
        persistAll();
    }

    // EW
    public List<EwDef> getAllEw() {
        return ewSystems.values().stream().sorted(Comparator.comparing(EwDef::name)).toList();
    }

    public Optional<EwDef> getEw(String id) {
        return Optional.ofNullable(ewSystems.get(id));
    }

    public EwDef saveEw(EwDef ew) {
        String id = (ew.id() == null || ew.id().isBlank()) ? "ew-" + UUID.randomUUID().toString().substring(0, 8) : ew.id();
        EwDef normalized = new EwDef(
                id, ew.name(), ew.radiusM(), ew.jamUavControl(), ew.jamGnss(), ew.jamRadioComms(), ew.power(), ew.description()
        );
        ewSystems.put(id, normalized);
        persistAll();
        return normalized;
    }

    public void deleteEw(String id) {
        ewSystems.remove(id);
        persistAll();
    }

    // Templates
    public List<UnitTemplate> getAllTemplates() {
        return templates.values().stream().sorted(Comparator.comparing(UnitTemplate::name)).toList();
    }

    public Optional<UnitTemplate> getTemplate(String id) {
        return Optional.ofNullable(templates.get(id));
    }

    public UnitTemplate saveTemplate(UnitTemplate t) {
        String id = (t.id() == null || t.id().isBlank()) ? "tpl-" + UUID.randomUUID().toString().substring(0, 8) : t.id();
        UnitTemplate normalized = new UnitTemplate(
                id, t.name(), t.shortName(), t.category(), t.defaultFaction(), t.sidc(), t.archetype3d(),
                t.personnelCount(), t.maxHealth(), t.thermalSignature(), t.visualSignature(),
                t.radarCrossSection(), t.radioRangeM(),
                t.armor() != null ? t.armor() : new ArmorProfile(0, 0, 0, 0),
                t.mobility() != null ? t.mobility() : new MobilityProfile(MobilityDomain.FOOT, 6, 0.9, 0.8, 45, false, 0, 0),
                t.weaponIds() != null ? List.copyOf(t.weaponIds()) : List.of(),
                t.sensorIds() != null ? List.copyOf(t.sensorIds()) : List.of(),
                t.ewIds() != null ? List.copyOf(t.ewIds()) : List.of(),
                t.canInspect(), t.canDetain(), t.canDeployTraps(), t.description()
        );
        templates.put(id, normalized);
        persistAll();
        return normalized;
    }

    public void deleteTemplate(String id) {
        templates.remove(id);
        persistAll();
    }
}
