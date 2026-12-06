package ua.talos.sim;

import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ua.talos.catalog.CatalogService;
import ua.talos.catalog.model.MobilityDomain;
import ua.talos.catalog.model.UnitTemplate;
import ua.talos.catalog.model.WeaponDef;
import ua.talos.scenario.ScenarioService;
import ua.talos.scenario.model.*;
import ua.talos.sim.model.*;
import ua.talos.terrain.MapService;
import ua.talos.terrain.TerrainMath;
import ua.talos.terrain.model.TerrainMap;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

@Service
public class SimulationEngine {

    private final CatalogService catalog;
    private final MapService mapService;
    private final ScenarioService scenarioService;
    private final CombatEngine combatEngine;
    private final SensorEngine sensorEngine;
    private final BorderEngine borderEngine;
    private final AiEngine aiEngine;
    private final AarRecorder aar;

    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "talos-sim-loop");
        t.setDaemon(true);
        return t;
    });

    private final Map<String, SimEntity> entities = new ConcurrentHashMap<>();
    private final Map<String, Map<String, DetectionContact>> contactsByFaction = new ConcurrentHashMap<>();
    private final List<FootprintTrack> tracks = new CopyOnWriteArrayList<>();
    private final List<Projectile> projectiles = new CopyOnWriteArrayList<>();
    private final List<SimEffect> effects = new CopyOnWriteArrayList<>();
    private final List<TacticalGraphic> graphics = new CopyOnWriteArrayList<>();
    private volatile List<EwZoneView> ewZones = List.of();

    private volatile String activeScenarioId;
    private volatile String activeScenarioName = "Не обрано";
    private volatile String activeMapId;
    private volatile double simTime = 0.0;
    private volatile boolean running = false;
    private volatile double timeScale = 1.0;
    private volatile double timeOfDayHours = 10.0;
    private volatile WeatherType weather = WeatherType.CLEAR;
    private volatile int connectedSeats = 0;

    private final List<Consumer<SimulationEngine>> tickListeners = new CopyOnWriteArrayList<>();
    private int tickCounter = 0;

    public SimulationEngine(
            CatalogService catalog,
            MapService mapService,
            ScenarioService scenarioService,
            @Value("${talos.tick-rate-hz:10}") int tickRateHz,
            @Value("${talos.aar-snapshot-interval-sec:2.0}") double aarIntervalSec
    ) {
        this.catalog = catalog;
        this.mapService = mapService;
        this.scenarioService = scenarioService;
        this.combatEngine = new CombatEngine(catalog);
        this.sensorEngine = new SensorEngine(catalog);
        this.borderEngine = new BorderEngine(catalog);
        this.aiEngine = new AiEngine(catalog, combatEngine);
        this.aar = new AarRecorder(aarIntervalSec);

        long periodMs = Math.max(50L, 1000L / Math.max(1, tickRateHz));
        executor.scheduleAtFixedRate(() -> {
            try {
                step(periodMs / 1000.0);
            } catch (Exception e) {
                // Keep simulation loop resilient
                e.printStackTrace();
            }
        }, 500L, periodMs, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    public void addTickListener(Consumer<SimulationEngine> listener) {
        tickListeners.add(listener);
    }

    public void setConnectedSeats(int count) {
        this.connectedSeats = count;
    }

    public synchronized void loadScenario(String scenarioId) {
        ScenarioDef scen = scenarioService.getScenario(scenarioId)
                .orElseThrow(() -> new NoSuchElementException("Scenario not found: " + scenarioId));
        TerrainMap map = mapService.getMap(scen.mapId())
                .orElseThrow(() -> new NoSuchElementException("Map not found: " + scen.mapId()));

        this.running = false;
        this.simTime = 0.0;
        this.activeScenarioId = scen.id();
        this.activeScenarioName = scen.name();
        this.activeMapId = scen.mapId();
        this.timeOfDayHours = scen.timeOfDayHours();
        this.weather = scen.weather() != null ? scen.weather() : WeatherType.CLEAR;

        entities.clear();
        contactsByFaction.clear();
        tracks.clear();
        projectiles.clear();
        effects.clear();
        graphics.clear();
        graphics.addAll(scen.graphics());
        combatEngine.resetStats();
        aar.reset();

        for (UnitPlacement p : scen.placements()) {
            SimEntity e = createEntityFromPlacement(p, map);
            if (e != null) {
                entities.put(e.getId(), e);
            }
        }

        // Initial sensor pass so starting positions have detections immediately
        ewZones = sensorEngine.evaluateEwAndComms(entities.values());
        sensorEngine.updateDetections(simTime, 0.2, map, timeOfDayHours, weather, entities.values(), contactsByFaction, tracks, aar, effects);
        aar.recordLog(new SimLogEntry(0.0, "EXCON", "ALL", "Завантажено сценарій: " + scen.name(), null, null));
        aar.maybeRecordSnapshot(simTime, entities.values(), 0, true);
        notifyListeners();
    }

    private SimEntity createEntityFromPlacement(UnitPlacement p, TerrainMap map) {
        UnitTemplate tpl = catalog.getTemplate(p.templateId()).orElse(null);
        if (tpl == null) return null;

        SimEntity e = new SimEntity();
        e.setId(p.id() != null && !p.id().isBlank() ? p.id() : "ent-" + UUID.randomUUID().toString().substring(0, 8));
        e.setCallsign(p.callsign());
        e.setTemplateId(tpl.id());
        e.setFaction(p.faction() != null ? p.faction() : Faction.BLUE);
        e.setParentId(p.parentId());
        e.setSeatRole(p.seatRole() != null ? p.seatRole() : (e.getFaction() + "_CMD"));
        double x = TerrainMath.clamp(p.x(), 10, map.getWidthM() - 10);
        double y = TerrainMath.clamp(p.y(), 10, map.getHeightM() - 10);
        boolean isAir = tpl.mobility().domain() == MobilityDomain.AIR_ROTARY || tpl.mobility().domain() == MobilityDomain.AIR_FIXED;
        e.setX(x);
        e.setY(y);
        e.setZ(TerrainMath.getElevation(map, x, y) + (isAir ? tpl.mobility().cruiseAltitudeM() : 0.0));
        e.setOriginX(x);
        e.setOriginY(y);
        e.setLastFootprintX(x);
        e.setLastFootprintY(y);
        e.setHeadingDeg(p.headingDeg());
        e.setHealth(tpl.maxHealth());
        e.setMaxHealth(tpl.maxHealth());
        e.setDisguisedAsCivilian(p.disguisedAsCivilian());
        e.setViolator(p.isViolator());

        for (String wId : tpl.weaponIds()) {
            WeaponDef w = catalog.getWeapon(wId).orElse(null);
            if (w != null) {
                e.getAmmo().put(wId, w.defaultAmmo());
                e.getWeaponCooldowns().put(wId, 0.0);
            }
        }

        if (p.initialOrderType() != null && !"NONE".equals(p.initialOrderType()) && p.targetX() != null && p.targetY() != null) {
            SimOrder initOrder = new SimOrder(p.initialOrderType(), p.targetX(), p.targetY(), null, "COLUMN", List.of(), "PATROL".equals(p.initialOrderType()), null);
            e.setCurrentOrder(initOrder);
            if (!"UAV_ORBIT".equals(p.initialOrderType()) && !"FIRE_MISSION".equals(p.initialOrderType())) {
                e.setCurrentPath(TerrainMath.findPath(map, x, y, p.targetX(), p.targetY(), tpl.mobility()));
                e.setPathIndex(0);
            }
        }
        return e;
    }

    private synchronized void step(double realDt) {
        TerrainMap map = activeMapId != null ? mapService.getMap(activeMapId).orElse(null) : null;
        if (map == null) return;

        if (running) {
            double dt = realDt * timeScale;
            simTime += dt;
            // Advance clock slightly (1 sim hour = 3600s)
            timeOfDayHours = (timeOfDayHours + dt / 3600.0) % 24.0;

            combatEngine.updateCooldownsAndSuppression(dt, entities.values());
            ewZones = sensorEngine.evaluateEwAndComms(entities.values());
            sensorEngine.updateDetections(simTime, dt, map, timeOfDayHours, weather, entities.values(), contactsByFaction, tracks, aar, effects);
            borderEngine.updateFootprints(simTime, map, entities.values(), tracks);

            for (SimEntity e : entities.values()) {
                Map<String, DetectionContact> fContacts = contactsByFaction.getOrDefault(e.getFaction().name(), Map.of());
                aiEngine.tickEntity(simTime, dt, map, e, entities.values(), fContacts, projectiles, effects, aar);
                borderEngine.processInspectionAndDetention(simTime, e, entities.values(), effects, aar);
                combatEngine.checkMinefieldHazard(simTime, dt, map, e, effects, aar);
            }

            combatEngine.updateProjectiles(simTime, dt, map, entities.values(), projectiles, effects, aar);
            effects.removeIf(ef -> (simTime - ef.createdSimTime()) > ef.durationSec());
            aar.maybeRecordSnapshot(simTime, entities.values(), combatEngine.getShotsFired(), false);
        }

        // Broadcast at 5 Hz when running, or 2 Hz when paused
        tickCounter++;
        if ((running && tickCounter % 2 == 0) || (!running && tickCounter % 5 == 0)) {
            notifyListeners();
        }
    }

    public void notifyListeners() {
        for (Consumer<SimulationEngine> l : tickListeners) {
            l.accept(this);
        }
    }

    public synchronized void setRunning(boolean running) {
        this.running = running;
        aar.recordLog(new SimLogEntry(simTime, "EXCON", "ALL", running ? "Симуляцію запущено" : "Симуляцію призупинено", null, null));
        notifyListeners();
    }

    public synchronized void setTimeScale(double scale) {
        this.timeScale = TerrainMath.clamp(scale, 0.25, 10.0);
        notifyListeners();
    }

    public synchronized void setEnvironment(Double timeOfDayHours, WeatherType weather) {
        if (timeOfDayHours != null) this.timeOfDayHours = ((timeOfDayHours % 24.0) + 24.0) % 24.0;
        if (weather != null) this.weather = weather;
        aar.recordLog(new SimLogEntry(simTime, "EXCON", "ALL",
                String.format("Умови змінено: %02d:%02d, %s", (int) this.timeOfDayHours, (int) ((this.timeOfDayHours % 1) * 60), this.weather.label),
                null, null));
        notifyListeners();
    }

    public synchronized void issueGroupOrder(List<String> entityIds, SimOrder baseOrder, String issuerRole) {
        TerrainMap map = activeMapId != null ? mapService.getMap(activeMapId).orElse(null) : null;
        if (map == null || entityIds == null || entityIds.isEmpty()) return;

        List<SimEntity> targets = entityIds.stream()
                .map(entities::get)
                .filter(Objects::nonNull)
                .filter(e -> e.isAlive() && !e.isDetained())
                .filter(e -> "EXCON".equalsIgnoreCase(issuerRole) || e.getFaction().name().equalsIgnoreCase(issuerRole))
                .toList();
        if (targets.isEmpty()) return;

        // Calculate group centroid & advance direction for formation offsets
        double avgX = targets.stream().mapToDouble(SimEntity::getX).average().orElse(0);
        double avgY = targets.stream().mapToDouble(SimEntity::getY).average().orElse(0);
        double tx = baseOrder.targetX() != null ? baseOrder.targetX() : avgX;
        double ty = baseOrder.targetY() != null ? baseOrder.targetY() : avgY;
        double axisAngle = Math.atan2(ty - avgY, tx - avgX);
        double fwdX = Math.cos(axisAngle), fwdY = Math.sin(axisAngle);
        double rightX = -fwdY, rightY = fwdX;

        String formation = baseOrder.formation() != null ? baseOrder.formation() : "COLUMN";
        double spacing = 75.0;

        for (int i = 0; i < targets.size(); i++) {
            SimEntity e = targets.get(i);
            UnitTemplate tpl = catalog.getTemplate(e.getTemplateId()).orElse(null);
            if (tpl == null) continue;

            double offsetRight = 0, offsetBack = 0;
            if (targets.size() > 1) {
                int centered = i - (targets.size() - 1) / 2;
                switch (formation.toUpperCase()) {
                    case "LINE" -> offsetRight = centered * spacing;
                    case "WEDGE" -> {
                        int rank = (i + 1) / 2;
                        int side = (i % 2 == 1) ? 1 : -1;
                        if (i > 0) {
                            offsetRight = side * rank * spacing * 0.85;
                            offsetBack = -rank * spacing * 0.75;
                        }
                    }
                    case "ECHELON" -> {
                        offsetRight = i * spacing * 0.75;
                        offsetBack = -i * spacing * 0.65;
                    }
                    default -> offsetBack = -i * spacing * 0.85; // COLUMN
                }
            }

            Double unitTx = baseOrder.targetX() != null
                    ? TerrainMath.clamp(tx + rightX * offsetRight + fwdX * offsetBack, 20, map.getWidthM() - 20)
                    : null;
            Double unitTy = baseOrder.targetY() != null
                    ? TerrainMath.clamp(ty + rightY * offsetRight + fwdY * offsetBack, 20, map.getHeightM() - 20)
                    : null;

            SimOrder unitOrder = new SimOrder(
                    baseOrder.type(), unitTx, unitTy, baseOrder.targetEntityId(),
                    formation, baseOrder.waypoints() != null ? baseOrder.waypoints() : List.of(),
                    "PATROL".equals(baseOrder.type()) || baseOrder.patrolLoop(),
                    baseOrder.weaponId()
            );
            e.setCurrentOrder(unitOrder);
            e.setOriginX(e.getX());
            e.setOriginY(e.getY());

            if ("HOLD".equals(unitOrder.type()) || "OVERWATCH".equals(unitOrder.type()) || "NONE".equals(unitOrder.type())) {
                e.setCurrentPath(new ArrayList<>());
                e.setPathIndex(0);
            } else if (unitTx != null && unitTy != null
                    && !"FIRE_MISSION".equals(unitOrder.type())
                    && !"UAV_ORBIT".equals(unitOrder.type())
                    && !"FPV_STRIKE".equals(unitOrder.type())) {
                e.setCurrentPath(TerrainMath.findPath(map, e.getX(), e.getY(), unitTx, unitTy, tpl.mobility()));
                e.setPathIndex(0);
            }
        }

        aar.recordLog(new SimLogEntry(
                simTime, "ORDER", targets.get(0).getFaction().name(),
                "Наказ [" + baseOrder.type() + " / " + formation + "] для " + targets.size() + " підрозд. (" + targets.get(0).getCallsign() + (targets.size() > 1 ? " та ін." : "") + ")",
                baseOrder.targetX(), baseOrder.targetY()
        ));
        notifyListeners();
    }

    public synchronized SimEntity spawnLiveEntity(UnitPlacement placement) {
        TerrainMap map = activeMapId != null ? mapService.getMap(activeMapId).orElse(null) : null;
        if (map == null) throw new IllegalStateException("No active map loaded");
        SimEntity e = createEntityFromPlacement(placement, map);
        if (e == null) throw new IllegalArgumentException("Unknown templateId: " + placement.templateId());
        entities.put(e.getId(), e);
        aar.recordLog(new SimLogEntry(simTime, "EXCON", "ALL", "EXCON додав підрозділ: " + e.getCallsign() + " (" + e.getFaction() + ")", e.getX(), e.getY()));
        notifyListeners();
        return e;
    }

    public synchronized void removeEntity(String entityId) {
        SimEntity removed = entities.remove(entityId);
        if (removed != null) {
            for (Map<String, DetectionContact> fMap : contactsByFaction.values()) {
                fMap.remove(entityId);
            }
            notifyListeners();
        }
    }

    public synchronized void healAndResupply(String entityId) {
        SimEntity e = entities.get(entityId);
        if (e == null) return;
        UnitTemplate tpl = catalog.getTemplate(e.getTemplateId()).orElse(null);
        if (tpl == null) return;
        e.setAlive(true);
        e.setDetained(false);
        e.setHealth(tpl.maxHealth());
        e.setSuppression(0.0);
        e.setFuelPct(100.0);
        e.setBatteryPct(100.0);
        e.setStatusText("Поповнено БК/стан");
        for (String wId : tpl.weaponIds()) {
            catalog.getWeapon(wId).ifPresent(w -> e.getAmmo().put(wId, w.defaultAmmo()));
        }
        notifyListeners();
    }

    public synchronized TacticalGraphic addGraphic(TacticalGraphic g) {
        String id = (g.id() == null || g.id().isBlank()) ? "gfx-" + UUID.randomUUID().toString().substring(0, 6) : g.id();
        TacticalGraphic created = new TacticalGraphic(id, g.faction(), g.type(), g.label(), g.color(), g.points());
        graphics.add(created);
        notifyListeners();
        return created;
    }

    public synchronized void deleteGraphic(String id) {
        graphics.removeIf(g -> g.id().equals(id));
        notifyListeners();
    }

    public SimStateView buildStateView(String viewerRole) {
        String role = (viewerRole == null || viewerRole.isBlank()) ? "EXCON" : viewerRole.toUpperCase();
        boolean isExcon = "EXCON".equals(role);

        List<SimEntity> visibleEntities;
        List<DetectionContact> visibleContacts;
        List<FootprintTrack> visibleTracks;
        List<EwZoneView> visibleEw;

        if (isExcon) {
            visibleEntities = new ArrayList<>(entities.values());
            visibleContacts = contactsByFaction.values().stream()
                    .flatMap(m -> m.values().stream())
                    .toList();
            visibleTracks = List.copyOf(tracks);
            visibleEw = ewZones;
        } else {
            visibleEntities = entities.values().stream()
                    .filter(e -> e.getFaction().name().equals(role))
                    .toList();
            visibleContacts = new ArrayList<>(contactsByFaction.getOrDefault(role, Map.of()).values());
            visibleTracks = tracks.stream()
                    .filter(tr -> "BLUE".equals(role) ? tr.isDetectedByBlue() : tr.isDetectedByRed())
                    .toList();
            visibleEw = ewZones.stream()
                    .filter(z -> z.faction().equals(role))
                    .toList();
        }

        int blueTotal = 0, blueAlive = 0, redTotal = 0, redAlive = 0, civTotal = 0, detained = 0;
        for (SimEntity e : entities.values()) {
            switch (e.getFaction()) {
                case BLUE -> { blueTotal++; if (e.isAlive()) blueAlive++; }
                case RED -> { redTotal++; if (e.isAlive() && !e.isDetained()) redAlive++; }
                case CIVILIAN, NEUTRAL -> civTotal++;
            }
            if (e.isDetained()) detained++;
        }

        List<TacticalGraphic> visibleGraphics = isExcon
                ? List.copyOf(graphics)
                : graphics.stream().filter(g -> g.faction() == null || g.faction().name().equals(role)).toList();

        return new SimStateView(
                Math.round(simTime * 10.0) / 10.0,
                running,
                timeScale,
                Math.round(timeOfDayHours * 100.0) / 100.0,
                weather,
                activeScenarioId,
                activeScenarioName,
                activeMapId,
                role,
                visibleEntities,
                visibleContacts,
                visibleTracks,
                List.copyOf(projectiles),
                List.copyOf(effects),
                visibleEw,
                visibleGraphics,
                aar.getRecentLogs(role, 80),
                new SimStats(blueTotal, blueAlive, redTotal, redAlive, civTotal, detained, combatEngine.getShotsFired(), combatEngine.getHitsLanded()),
                connectedSeats
        );
    }

    public List<AarSnapshot> getAarSnapshots() {
        return aar.getSnapshots();
    }

    public List<SimLogEntry> getAarLogs() {
        return aar.getAllLogs();
    }

    public String getActiveScenarioId() { return activeScenarioId; }
    public String getActiveMapId() { return activeMapId; }
}
