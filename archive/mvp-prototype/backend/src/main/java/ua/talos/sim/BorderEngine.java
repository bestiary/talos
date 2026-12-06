package ua.talos.sim;

import ua.talos.catalog.CatalogService;
import ua.talos.catalog.model.MobilityDomain;
import ua.talos.catalog.model.UnitTemplate;
import ua.talos.scenario.model.Faction;
import ua.talos.terrain.TerrainMath;
import ua.talos.terrain.model.SurfaceType;
import ua.talos.terrain.model.TerrainMap;
import ua.talos.sim.model.*;

import java.util.*;

public class BorderEngine {

    private final CatalogService catalog;

    public BorderEngine(CatalogService catalog) {
        this.catalog = catalog;
    }

    public void updateFootprints(double simTime, TerrainMap map, Collection<SimEntity> entities, List<FootprintTrack> tracks) {
        // Expire old tracks (> 15 min sim time, except KSS tracks last 30 min)
        tracks.removeIf(tr -> (simTime - tr.getCreatedSimTime()) > (tr.isOnKss() ? 1800.0 : 900.0));
        if (tracks.size() > 600) {
            tracks.subList(0, tracks.size() - 600).clear();
        }

        for (SimEntity e : entities) {
            if (!e.isAlive() || e.isDetained() || e.getSpeedMs() < 0.25) continue;
            UnitTemplate tpl = catalog.getTemplate(e.getTemplateId()).orElse(null);
            if (tpl == null) continue;
            if (tpl.mobility().domain() == MobilityDomain.AIR_ROTARY || tpl.mobility().domain() == MobilityDomain.AIR_FIXED || tpl.mobility().domain() == MobilityDomain.STATIONARY) {
                continue;
            }

            SurfaceType surf = TerrainMath.getSurface(map, e.getX(), e.getY());
            boolean onKss = (surf == SurfaceType.KSS);
            double spacing = onKss ? 35.0 : 95.0;

            double moved = Math.hypot(e.getX() - e.getLastFootprintX(), e.getY() - e.getLastFootprintY());
            if (moved >= spacing && (onKss || surf == SurfaceType.FOREST || surf == SurfaceType.SWAMP || surf == SurfaceType.OPEN)) {
                e.setLastFootprintX(e.getX());
                e.setLastFootprintY(e.getY());
                // Only record tracks for RED / violators / disguised groups or on KSS
                if (onKss || e.isViolator() || e.isDisguisedAsCivilian() || e.getFaction() == Faction.RED) {
                    tracks.add(new FootprintTrack(
                            "trk-" + UUID.randomUUID().toString().substring(0, 6),
                            e.getX(), e.getY(), e.getHeadingDeg(), simTime,
                            e.getId(), e.getFaction().name(), onKss
                    ));
                }
            }
        }
    }

    public void processInspectionAndDetention(
            double simTime,
            SimEntity actor,
            Collection<SimEntity> entities,
            List<SimEffect> effects,
            AarRecorder aar
    ) {
        if (!actor.isAlive() || actor.isDetained()) return;
        UnitTemplate actorTpl = catalog.getTemplate(actor.getTemplateId()).orElse(null);
        if (actorTpl == null) return;

        // Automatic checkpoint / patrol close-range inspection (<= 110m)
        if (actorTpl.canInspect()) {
            for (SimEntity other : entities) {
                if (!other.isAlive() || other.isDetained() || other.getFaction() == actor.getFaction()) continue;
                double d = Math.hypot(other.getX() - actor.getX(), other.getY() - actor.getY());
                if (d <= 115.0 && other.isDisguisedAsCivilian() && !other.isRevealedHostile()) {
                    other.setRevealedHostile(true);
                    effects.add(new SimEffect("eff-" + UUID.randomUUID().toString().substring(0, 6),
                            "TRAP_ALERT", other.getX(), other.getY(), other.getZ() + 2.0, 40.0, simTime, 3.0));
                    aar.recordLog(new SimLogEntry(
                            simTime, "BORDER", actor.getFaction().name(),
                            "ПЕРЕВІРКА! " + actor.getCallsign() + " викрив замаскованого порушника / ДРГ: " + other.getCallsign() + "!",
                            other.getX(), other.getY()
                    ));
                }
            }
        }

        // Explicit DETAIN_TARGET or INSPECT_TARGET order
        SimOrder order = actor.getCurrentOrder();
        if (order == null || order.targetEntityId() == null) return;
        if (!"DETAIN_TARGET".equals(order.type()) && !"INSPECT_TARGET".equals(order.type())) return;

        SimEntity target = entities.stream().filter(e -> e.getId().equals(order.targetEntityId())).findFirst().orElse(null);
        if (target == null || !target.isAlive() || target.isDetained()) {
            actor.setCurrentOrder(SimOrder.none());
            actor.setStatusText("Завдання виконано");
            return;
        }

        double dist = Math.hypot(target.getX() - actor.getX(), target.getY() - actor.getY());
        if (dist <= 85.0) {
            if ("INSPECT_TARGET".equals(order.type())) {
                if (target.isDisguisedAsCivilian() || target.isViolator() || target.getFaction() == Faction.RED) {
                    target.setRevealedHostile(true);
                    aar.recordLog(new SimLogEntry(simTime, "BORDER", actor.getFaction().name(),
                            actor.getCallsign() + " перевірив " + target.getCallsign() + " — виявлено порушення / зброю!",
                            target.getX(), target.getY()));
                } else {
                    aar.recordLog(new SimLogEntry(simTime, "BORDER", actor.getFaction().name(),
                            actor.getCallsign() + " перевірив " + target.getCallsign() + " — цивільний, порушень немає.",
                            target.getX(), target.getY()));
                }
                actor.setCurrentOrder(SimOrder.none());
                actor.setStatusText("Перевірку завершено");
            } else if ("DETAIN_TARGET".equals(order.type()) && actorTpl.canDetain()) {
                target.setDetained(true);
                target.setRevealedHostile(true);
                target.setSpeedMs(0.0);
                target.setCurrentOrder(SimOrder.none());
                target.setCurrentPath(new ArrayList<>());
                target.setStatusText("ЗАТРИМАНО");
                actor.setCurrentOrder(SimOrder.none());
                actor.setStatusText("Порушника затримано");
                effects.add(new SimEffect("eff-" + UUID.randomUUID().toString().substring(0, 6),
                        "DETAIN", target.getX(), target.getY(), target.getZ() + 2.0, 35.0, simTime, 4.0));
                aar.recordLog(new SimLogEntry(simTime, "BORDER", "ALL",
                        "ЗАТРИМАННЯ! " + actor.getCallsign() + " затримав " + target.getCallsign() + "!",
                        target.getX(), target.getY()));
            }
        }
    }
}
