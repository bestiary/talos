package ua.talos.sim;

import ua.talos.catalog.CatalogService;
import ua.talos.catalog.model.*;
import ua.talos.scenario.model.Faction;
import ua.talos.scenario.model.WeatherType;
import ua.talos.terrain.TerrainMath;
import ua.talos.terrain.model.*;
import ua.talos.sim.model.*;

import java.util.*;

public class SensorEngine {

    private final CatalogService catalog;

    public SensorEngine(CatalogService catalog) {
        this.catalog = catalog;
    }

    public List<EwZoneView> evaluateEwAndComms(Collection<SimEntity> entities) {
        List<EwZoneView> zones = new ArrayList<>();
        for (SimEntity e : entities) {
            if (!e.isAlive() || e.isDetained()) continue;
            UnitTemplate tpl = catalog.getTemplate(e.getTemplateId()).orElse(null);
            if (tpl == null || tpl.ewIds() == null || tpl.ewIds().isEmpty()) continue;
            for (String ewId : tpl.ewIds()) {
                EwDef ew = catalog.getEw(ewId).orElse(null);
                if (ew == null) continue;
                zones.add(new EwZoneView(
                        e.getId(), e.getFaction().name(), ew.name(),
                        e.getX(), e.getY(), ew.radiusM(),
                        ew.jamUavControl(), ew.jamGnss(), ew.jamRadioComms()
                ));
            }
        }

        // Apply EW effects to hostile entities
        for (SimEntity e : entities) {
            if (!e.isAlive()) {
                e.setUnderEwJamming(false);
                e.setCommsConnected(false);
                continue;
            }
            UnitTemplate tpl = catalog.getTemplate(e.getTemplateId()).orElse(null);
            boolean isAir = tpl != null && (tpl.mobility().domain() == MobilityDomain.AIR_ROTARY || tpl.mobility().domain() == MobilityDomain.AIR_FIXED);
            boolean jammed = false;
            boolean radioJammed = false;

            for (EwZoneView z : zones) {
                if (z.faction().equals(e.getFaction().name())) continue;
                double d = Math.hypot(e.getX() - z.x(), e.getY() - z.y());
                if (d <= z.radiusM()) {
                    if (isAir && (z.jamUavControl() || z.jamGnss())) jammed = true;
                    if (z.jamRadioComms()) radioJammed = true;
                }
            }
            e.setUnderEwJamming(jammed || radioJammed);
            e.setCommsConnected(!radioJammed);
        }
        return zones;
    }

    public void updateDetections(
            double simTime,
            double dt,
            TerrainMap map,
            double timeOfDayHours,
            WeatherType weather,
            Collection<SimEntity> entities,
            Map<String, Map<String, DetectionContact>> contactsByFaction,
            List<FootprintTrack> tracks,
            AarRecorder aar,
            List<SimEffect> effects
    ) {
        boolean isNight = timeOfDayHours < 5.5 || timeOfDayHours > 20.5;
        double daylightFactor = isNight ? 0.22 : (timeOfDayHours < 7.0 || timeOfDayHours > 19.0 ? 0.65 : 1.0);

        // 1. Decay old contacts (> 45s unseen)
        for (Map<String, DetectionContact> fMap : contactsByFaction.values()) {
            fMap.entrySet().removeIf(entry -> (simTime - entry.getValue().lastSeenSimTime()) > 45.0);
        }

        // 2. Sensor-to-Entity detection
        for (SimEntity observer : entities) {
            if (!observer.isAlive() || observer.isDetained()) continue;
            if (observer.getFaction() != Faction.BLUE && observer.getFaction() != Faction.RED) continue;

            UnitTemplate obsTpl = catalog.getTemplate(observer.getTemplateId()).orElse(null);
            if (obsTpl == null || obsTpl.sensorIds().isEmpty()) continue;

            boolean obsIsAir = obsTpl.mobility().domain() == MobilityDomain.AIR_ROTARY || obsTpl.mobility().domain() == MobilityDomain.AIR_FIXED;
            double obsHeight = obsIsAir ? Math.max(30.0, obsTpl.mobility().cruiseAltitudeM()) : 2.3;
            // Elevation bonus if observer is inside a tower/building
            BuildingFeature obsBld = TerrainMath.getBuildingAt(map, observer.getX(), observer.getY());
            if (!obsIsAir && obsBld != null) {
                obsHeight = Math.max(obsHeight, obsBld.getHeightM() - 1.5);
            }

            Map<String, DetectionContact> factionContacts = contactsByFaction.computeIfAbsent(
                    observer.getFaction().name(), k -> new HashMap<>()
            );

            // Detect footprints (especially K9 / Border patrol / UAV low pass)
            detectFootprints(observer, obsTpl, tracks, aar, simTime);

            for (SimEntity target : entities) {
                if (!target.isAlive() || target.getFaction() == observer.getFaction()) continue;
                UnitTemplate tgtTpl = catalog.getTemplate(target.getTemplateId()).orElse(null);
                if (tgtTpl == null) continue;

                double dist = Math.hypot(target.getX() - observer.getX(), target.getY() - observer.getY());
                boolean tgtIsAir = tgtTpl.mobility().domain() == MobilityDomain.AIR_ROTARY || tgtTpl.mobility().domain() == MobilityDomain.AIR_FIXED;
                double tgtHeight = tgtIsAir ? Math.max(25.0, tgtTpl.mobility().cruiseAltitudeM()) : 1.8;

                // Evaluate best sensor on observer
                double bestScore = 0.0;
                String bestSensorName = "";
                for (String sId : obsTpl.sensorIds()) {
                    SensorDef sensor = catalog.getSensor(sId).orElse(null);
                    if (sensor == null || dist > sensor.maxRangeM()) continue;
                    if (sensor.type() == SensorType.K9_TRACKER && dist > 180) continue;

                    double score = evaluateSensorScore(
                            map, observer, obsHeight, target, tgtTpl, tgtHeight,
                            sensor, dist, daylightFactor, weather, isNight
                    );
                    if (score > bestScore) {
                        bestScore = score;
                        bestSensorName = sensor.name();
                    }
                }

                if (bestScore >= 0.32) {
                    DetectionContact prev = factionContacts.get(target.getId());
                    double newConf = prev == null
                            ? Math.min(1.0, bestScore * (0.5 + dt))
                            : Math.min(1.0, Math.max(prev.confidence(), bestScore) + dt * 0.25);

                    boolean identified = newConf >= 0.68 || dist < 350.0;
                    String perceivedFaction;
                    String perceivedTplId;
                    String perceivedCallsign;

                    if (target.isDisguisedAsCivilian() && !target.isRevealedHostile()) {
                        // Disguised DRG / border violator looks CIVILIAN until inspected or opens fire!
                        perceivedFaction = identified ? Faction.CIVILIAN.name() : "UNKNOWN";
                        perceivedTplId = identified ? "tpl-civ-car" : target.getTemplateId();
                        perceivedCallsign = identified ? "Невстановлена група / цив." : "Контакт";
                    } else if (identified) {
                        perceivedFaction = target.getFaction().name();
                        perceivedTplId = target.getTemplateId();
                        perceivedCallsign = target.getCallsign();
                    } else {
                        perceivedFaction = "UNKNOWN";
                        perceivedTplId = target.getTemplateId();
                        perceivedCallsign = "Невідомий контакт";
                    }

                    boolean firstSight = (prev == null);
                    DetectionContact contact = new DetectionContact(
                            target.getId(),
                            observer.getFaction().name(),
                            target.getX(), target.getY(), target.getZ(),
                            target.getHeadingDeg(),
                            simTime,
                            Math.round(newConf * 100.0) / 100.0,
                            identified,
                            perceivedFaction,
                            perceivedTplId,
                            perceivedCallsign,
                            tgtTpl.archetype3d(),
                            target.isDetained(),
                            bestSensorName
                    );
                    factionContacts.put(target.getId(), contact);

                    if (firstSight && (target.getFaction() != Faction.CIVILIAN || target.isViolator())) {
                        aar.recordLog(new SimLogEntry(
                                simTime, "DETECTION", observer.getFaction().name(),
                                observer.getCallsign() + " виявив контакт [" + perceivedCallsign + "] (" + bestSensorName + ", " + Math.round(dist) + " м)",
                                target.getX(), target.getY()
                        ));
                    }
                }
            }
        }

        // 3. Static border sensor traps (фотопастки та сейсмодатчики)
        if (map.getSensorTraps() != null) {
            for (SensorTrapFeature trap : map.getSensorTraps()) {
                if (!trap.isActive()) continue;
                Map<String, DetectionContact> factionContacts = contactsByFaction.computeIfAbsent(trap.getFaction(), k -> new HashMap<>());
                for (SimEntity target : entities) {
                    if (!target.isAlive() || target.isDetained()) continue;
                    if (target.getFaction().name().equals(trap.getFaction())) continue;
                    UnitTemplate tgtTpl = catalog.getTemplate(target.getTemplateId()).orElse(null);
                    if (tgtTpl != null && (tgtTpl.mobility().domain() == MobilityDomain.AIR_ROTARY || tgtTpl.mobility().domain() == MobilityDomain.AIR_FIXED)) {
                        continue; // ground traps don't trigger on high-flying UAVs
                    }
                    double d = Math.hypot(target.getX() - trap.getX(), target.getY() - trap.getY());
                    if (d <= trap.getRadiusM() && target.getSpeedMs() > 0.2) {
                        boolean isNew = !factionContacts.containsKey(target.getId());
                        String perceivedF = (target.isDisguisedAsCivilian() && !target.isRevealedHostile())
                                ? "UNKNOWN" : target.getFaction().name();
                        factionContacts.put(target.getId(), new DetectionContact(
                                target.getId(), trap.getFaction(),
                                target.getX(), target.getY(), target.getZ(), target.getHeadingDeg(),
                                simTime, 0.82, "CAMERA_TRAP".equals(trap.getSensorType()),
                                perceivedF, target.getTemplateId(),
                                "Спрацювання: " + trap.getName(),
                                tgtTpl != null ? tgtTpl.archetype3d() : "INFANTRY",
                                target.isDetained(), trap.getName()
                        ));
                        if (isNew) {
                            effects.add(new SimEffect(
                                    "eff-" + UUID.randomUUID().toString().substring(0, 6),
                                    "TRAP_ALERT", trap.getX(), trap.getY(),
                                    TerrainMath.getElevation(map, trap.getX(), trap.getY()) + 2.0,
                                    trap.getRadiusM(), simTime, 4.0
                            ));
                            aar.recordLog(new SimLogEntry(
                                    simTime, "BORDER", trap.getFaction(),
                                    "ТРИВОГА! " + trap.getName() + " зафіксував рух у секторі (" + Math.round(trap.getX()) + ", " + Math.round(trap.getY()) + ")",
                                    trap.getX(), trap.getY()
                            ));
                        }
                    }
                }
            }
        }
    }

    private void detectFootprints(SimEntity observer, UnitTemplate obsTpl, List<FootprintTrack> tracks, AarRecorder aar, double simTime) {
        double maxTrackRange = 0.0;
        for (String sId : obsTpl.sensorIds()) {
            SensorDef s = catalog.getSensor(sId).orElse(null);
            if (s != null && s.detectsFootprints()) {
                maxTrackRange = Math.max(maxTrackRange, s.type() == SensorType.K9_TRACKER ? 260.0 : 140.0);
            }
        }
        if (maxTrackRange <= 0) return;

        for (FootprintTrack tr : tracks) {
            boolean already = observer.getFaction() == Faction.BLUE ? tr.isDetectedByBlue() : tr.isDetectedByRed();
            if (already) continue;
            if (observer.getFaction().name().equals(tr.getSourceFaction())) continue;
            double d = Math.hypot(tr.getX() - observer.getX(), tr.getY() - observer.getY());
            double effectiveRange = tr.isOnKss() ? maxTrackRange * 1.65 : maxTrackRange;
            if (d <= effectiveRange) {
                if (observer.getFaction() == Faction.BLUE) tr.setDetectedByBlue(true);
                else tr.setDetectedByRed(true);
                aar.recordLog(new SimLogEntry(
                        simTime, "BORDER", observer.getFaction().name(),
                        observer.getCallsign() + (tr.isOnKss() ? " виявив перетин КСС (свіжі сліди)!" : " виявив сліди руху невідомої групи"),
                        tr.getX(), tr.getY()
                ));
            }
        }
    }

    private double evaluateSensorScore(
            TerrainMap map,
            SimEntity observer, double obsHeight,
            SimEntity target, UnitTemplate tgtTpl, double tgtHeight,
            SensorDef sensor, double dist,
            double daylightFactor, WeatherType weather, boolean isNight
    ) {
        // Acoustic & SIGINT don't strictly need optical LOS
        if (sensor.type() == SensorType.ACOUSTIC) {
            double moveNoise = target.getSpeedMs() > 0.5 ? 1.0 : 0.25;
            double rangeFactor = 1.0 - (dist / sensor.maxRangeM());
            return sensor.detectionPower() * rangeFactor * moveNoise * Math.max(0.4, tgtTpl.thermalSignature());
        }

        LosResult los = TerrainMath.checkLineOfSight(map, observer.getX(), observer.getY(), obsHeight, target.getX(), target.getY(), tgtHeight);
        if (!los.visible()) return 0.0;

        double rangeNorm = 1.0 - Math.pow(dist / sensor.maxRangeM(), 1.35);
        if (rangeNorm <= 0.0) return 0.0;

        // Environment & foliage penalty
        SurfaceType tgtSurf = TerrainMath.getSurface(map, target.getX(), target.getY());
        double concealment = tgtSurf.concealmentBonus;
        BuildingFeature tgtBld = TerrainMath.getBuildingAt(map, target.getX(), target.getY());
        if (tgtBld != null) concealment = Math.max(concealment, 0.55);

        double foliagePenalty = Math.max(0.15, 1.0 - (los.foliageAccumulatedM() / 160.0) * (1.0 - sensor.foliagePenetration()));
        double moveBonus = target.getSpeedMs() > 1.0 ? 1.35 : 0.85;

        double channelMult;
        if (sensor.detectsThermal() || sensor.type() == SensorType.THERMAL || sensor.type() == SensorType.UAV_EO_IR) {
            double nightBonus = isNight ? Math.max(0.85, sensor.nightEfficiency()) : 1.0;
            channelMult = tgtTpl.thermalSignature() * weather.thermalVisibilityMult * nightBonus;
        } else if (sensor.type() == SensorType.GROUND_RADAR) {
            channelMult = tgtTpl.radarCrossSection() * (target.getSpeedMs() > 0.5 ? 1.4 : 0.45);
        } else if (sensor.type() == SensorType.NVG) {
            channelMult = tgtTpl.visualSignature() * weather.opticalVisibilityMult * (isNight ? sensor.nightEfficiency() : 0.7);
        } else {
            channelMult = tgtTpl.visualSignature() * weather.opticalVisibilityMult * daylightFactor;
        }

        double stealthMult = 1.0 - concealment * (1.0 - sensor.foliagePenetration() * 0.5);
        return sensor.detectionPower() * rangeNorm * channelMult * foliagePenalty * stealthMult * moveBonus;
    }
}
