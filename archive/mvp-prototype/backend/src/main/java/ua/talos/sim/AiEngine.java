package ua.talos.sim;

import ua.talos.catalog.CatalogService;
import ua.talos.catalog.model.*;
import ua.talos.scenario.model.Faction;
import ua.talos.terrain.TerrainMath;
import ua.talos.terrain.model.*;
import ua.talos.sim.model.*;

import java.util.*;

public class AiEngine {

    private final CatalogService catalog;
    private final CombatEngine combatEngine;

    public AiEngine(CatalogService catalog, CombatEngine combatEngine) {
        this.catalog = catalog;
        this.combatEngine = combatEngine;
    }

    public void tickEntity(
            double simTime,
            double dt,
            TerrainMap map,
            SimEntity entity,
            Collection<SimEntity> allEntities,
            Map<String, DetectionContact> factionContacts,
            List<Projectile> projectiles,
            List<SimEffect> effects,
            AarRecorder aar
    ) {
        if (!entity.isAlive() || entity.isDetained()) return;
        UnitTemplate tpl = catalog.getTemplate(entity.getTemplateId()).orElse(null);
        if (tpl == null) return;

        boolean isAir = tpl.mobility().domain() == MobilityDomain.AIR_ROTARY || tpl.mobility().domain() == MobilityDomain.AIR_FIXED;
        SurfaceType surf = TerrainMath.getSurface(map, entity.getX(), entity.getY());
        BuildingFeature bld = TerrainMath.getBuildingAt(map, entity.getX(), entity.getY());
        entity.setInCover(surf.coverBonus >= 0.35 || bld != null);

        // UAV Battery & EW Disruption
        if (isAir) {
            if (tpl.mobility().batteryMinutes() > 0) {
                double drainPerSec = 100.0 / (tpl.mobility().batteryMinutes() * 60.0);
                entity.setBatteryPct(Math.max(0.0, entity.getBatteryPct() - drainPerSec * dt));
                if (entity.getBatteryPct() <= 0.1) {
                    entity.setAlive(false);
                    entity.setSpeedMs(0);
                    entity.setStatusText("Розряд батареї");
                    return;
                }
            }
            if (entity.isUnderEwJamming()) {
                entity.setStatusText("Під дією РЕБ (втрата каналу!)");
                // FPV loses control / crashes under strong EW
                if (tpl.category() == UnitCategory.UAV_FPV && Math.random() < 0.25 * dt) {
                    entity.setAlive(false);
                    entity.setStatusText("Придушено РЕБ");
                    effects.add(new SimEffect("eff-" + UUID.randomUUID().toString().substring(0, 6),
                            "EXPLOSION", entity.getX(), entity.getY(), entity.getZ(), 10.0, simTime, 1.5));
                    aar.recordLog(new SimLogEntry(simTime, "EW", "ALL",
                            "РЕБ придушив FPV-дрон " + entity.getCallsign() + "!", entity.getX(), entity.getY()));
                    return;
                }
            }
        }

        SimOrder order = entity.getCurrentOrder();
        String orderType = order != null ? order.type() : "NONE";

        // Special UAV_ORBIT behavior
        if ("UAV_ORBIT".equals(orderType) && isAir && order.targetX() != null && order.targetY() != null) {
            double cx = order.targetX();
            double cy = order.targetY();
            double orbitR = tpl.mobility().domain() == MobilityDomain.AIR_FIXED ? 380.0 : 180.0;
            double distToCenter = Math.hypot(cx - entity.getX(), cy - entity.getY());
            double maxSpeedMs = tpl.mobility().maxSpeedKmh() / 3.6;

            if (distToCenter > orbitR + 60.0) {
                moveDirectlyToward(entity, cx, cy, maxSpeedMs, dt, map, tpl);
                entity.setStatusText("Політ у район розвідки");
            } else {
                entity.setOrbitAngleRad(entity.getOrbitAngleRad() + (maxSpeedMs / Math.max(80.0, orbitR)) * dt);
                double nx = TerrainMath.clamp(cx + Math.cos(entity.getOrbitAngleRad()) * orbitR, 20, map.getWidthM() - 20);
                double ny = TerrainMath.clamp(cy + Math.sin(entity.getOrbitAngleRad()) * orbitR, 20, map.getHeightM() - 20);
                entity.setHeadingDeg(Math.toDegrees(Math.atan2(ny - entity.getY(), nx - entity.getX())));
                entity.setX(nx);
                entity.setY(ny);
                entity.setZ(TerrainMath.getElevation(map, nx, ny) + tpl.mobility().cruiseAltitudeM());
                entity.setSpeedMs(maxSpeedMs);
                entity.setStatusText(entity.isUnderEwJamming() ? "РЕБ: перешкоди відео" : "Розвідка (кружляння)");
            }
            // Point gimbal toward orbit center (or nearest enemy contact)
            entity.setUavGimbalYawDeg(Math.toDegrees(Math.atan2(cy - entity.getY(), cx - entity.getX())));
            return;
        }

        // Special FPV_STRIKE behavior
        if ("FPV_STRIKE".equals(orderType) && isAir) {
            Double tx = order.targetX();
            Double ty = order.targetY();
            SimEntity lockedTarget = null;
            if (order.targetEntityId() != null) {
                lockedTarget = findById(allEntities, order.targetEntityId());
                if (lockedTarget != null && lockedTarget.isAlive()) {
                    tx = lockedTarget.getX();
                    ty = lockedTarget.getY();
                }
            }
            if (tx != null && ty != null) {
                double maxSpeedMs = tpl.mobility().maxSpeedKmh() / 3.6;
                double dist = Math.hypot(tx - entity.getX(), ty - entity.getY());
                moveDirectlyToward(entity, tx, ty, maxSpeedMs, dt, map, tpl);
                entity.setUavGimbalYawDeg(entity.getHeadingDeg());
                entity.setStatusText("Атака FPV (" + Math.round(dist) + " м)");
                if (dist <= 28.0) {
                    // Detonate FPV payload!
                    WeaponDef fpvWpn = tpl.weaponIds().stream()
                            .map(id -> catalog.getWeapon(id).orElse(null))
                            .filter(Objects::nonNull).findFirst().orElse(null);
                    if (fpvWpn != null) {
                        combatEngine.fireWeaponAtPoint(simTime, map, entity, fpvWpn, tx, ty,
                                TerrainMath.getElevation(map, tx, ty),
                                lockedTarget != null ? lockedTarget.getId() : null, projectiles, effects);
                    }
                    entity.setAlive(false);
                    entity.setHealth(0);
                    entity.setStatusText("Влучання FPV");
                    return;
                }
            }
            return;
        }

        // Special FIRE_MISSION (Artillery / Mortars)
        if ("FIRE_MISSION".equals(orderType) && order.targetX() != null && order.targetY() != null) {
            entity.setSpeedMs(0);
            boolean fired = combatEngine.fireIndirectMission(simTime, map, entity, order.targetX(), order.targetY(),
                    order.weaponId(), projectiles, effects, aar);
            entity.setStatusText(fired ? "Веде вогонь по цілі" : "Перезарядка / очікування");
            return;
        }

        // Track moving target for ATTACK_TARGET / INSPECT_TARGET / DETAIN_TARGET
        if (("ATTACK_TARGET".equals(orderType) || "INSPECT_TARGET".equals(orderType) || "DETAIN_TARGET".equals(orderType))
                && order.targetEntityId() != null) {
            SimEntity tgt = findById(allEntities, order.targetEntityId());
            if (tgt != null && tgt.isAlive() && !tgt.isDetained()) {
                double d = Math.hypot(tgt.getX() - entity.getX(), tgt.getY() - entity.getY());
                double stopDist = "ATTACK_TARGET".equals(orderType) ? Math.max(120.0, getBestDirectRange(tpl) * 0.72) : 45.0;
                if (d > stopDist) {
                    if (entity.getCurrentPath().isEmpty() || Math.hypot(
                            entity.getCurrentPath().get(entity.getCurrentPath().size() - 1)[0] - tgt.getX(),
                            entity.getCurrentPath().get(entity.getCurrentPath().size() - 1)[1] - tgt.getY()) > 120.0) {
                        entity.setCurrentPath(TerrainMath.findPath(map, entity.getX(), entity.getY(), tgt.getX(), tgt.getY(), tpl.mobility()));
                        entity.setPathIndex(0);
                    }
                    followPath(entity, tpl, map, dt);
                    entity.setStatusText("DETAIN_TARGET".equals(orderType) ? "Переслідування (затримання)" :
                            "INSPECT_TARGET".equals(orderType) ? "Зближення для перевірки" : "Зближення з ціллю");
                } else {
                    entity.setSpeedMs(0);
                    if ("ATTACK_TARGET".equals(orderType)) {
                        combatEngine.tryEngageTarget(simTime, map, entity, tgt, projectiles, effects, aar);
                        entity.setStatusText("Веде бій по " + tgt.getCallsign());
                    }
                }
            } else {
                entity.setCurrentOrder(SimOrder.none());
                entity.setStatusText("Ціль нейтралізовано");
            }
            return;
        }

        // Standard engagement check (self-defense / ATTACK_MOVE / OVERWATCH / PATROL)
        SimEntity nearestHostile = findBestVisibleHostile(entity, tpl, allEntities, factionContacts);
        boolean engaged = false;
        if (nearestHostile != null && entity.getFaction() != Faction.CIVILIAN) {
            // Disguised DRG holds fire unless revealed or enemy is within 180m
            double d = Math.hypot(nearestHostile.getX() - entity.getX(), nearestHostile.getY() - entity.getY());
            boolean holdDueToDisguise = entity.isDisguisedAsCivilian() && !entity.isRevealedHostile() && d > 170.0;
            if (!holdDueToDisguise && !"MOVE".equals(orderType)) {
                combatEngine.tryEngageTarget(simTime, map, entity, nearestHostile, projectiles, effects, aar);
                engaged = true;
            }
        }

        // Movement along path (MOVE, ATTACK_MOVE, PATROL, SEARCH_AREA)
        if (!entity.getCurrentPath().isEmpty() && entity.getPathIndex() < entity.getCurrentPath().size()) {
            // In ATTACK_MOVE, pause briefly if actively firing at close enemy
            if (engaged && "ATTACK_MOVE".equals(orderType) && entity.getSuppression() > 0.25) {
                entity.setSpeedMs(0);
                entity.setStatusText("Вогневий контакт");
            } else {
                followPath(entity, tpl, map, dt);
                entity.setStatusText(switch (orderType) {
                    case "PATROL" -> "Патрулювання";
                    case "SEARCH_AREA" -> "Пошукові дії";
                    case "ATTACK_MOVE" -> engaged ? "Наступ з боєм" : "Висування (атака)";
                    default -> "Марш / рух";
                });
            }
        } else {
            entity.setSpeedMs(0);
            // Loop patrol or search area
            if ("PATROL".equals(orderType) && order.targetX() != null && order.targetY() != null) {
                double distToTarget = Math.hypot(entity.getX() - order.targetX(), entity.getY() - order.targetY());
                double nextX = distToTarget < 120.0 ? entity.getOriginX() : order.targetX();
                double nextY = distToTarget < 120.0 ? entity.getOriginY() : order.targetY();
                entity.setCurrentPath(TerrainMath.findPath(map, entity.getX(), entity.getY(), nextX, nextY, tpl.mobility()));
                entity.setPathIndex(0);
            } else if ("SEARCH_AREA".equals(orderType) && order.targetX() != null && order.targetY() != null) {
                double ang = Math.random() * Math.PI * 2;
                double rad = 80.0 + Math.random() * 280.0;
                double nx = TerrainMath.clamp(order.targetX() + Math.cos(ang) * rad, 40, map.getWidthM() - 40);
                double ny = TerrainMath.clamp(order.targetY() + Math.sin(ang) * rad, 40, map.getHeightM() - 40);
                entity.setCurrentPath(TerrainMath.findPath(map, entity.getX(), entity.getY(), nx, ny, tpl.mobility()));
                entity.setPathIndex(0);
            } else {
                entity.setStatusText(engaged ? "Веде вогонь з позиції" : (entity.isInCover() ? "Оборона (в укритті)" : "Спостереження"));
            }
        }
    }

    private void followPath(SimEntity entity, UnitTemplate tpl, TerrainMap map, double dt) {
        if (tpl.mobility().domain() == MobilityDomain.STATIONARY) {
            entity.setSpeedMs(0);
            return;
        }
        double[] wp = entity.getCurrentPath().get(entity.getPathIndex());
        double dx = wp[0] - entity.getX();
        double dy = wp[1] - entity.getY();
        double dist = Math.hypot(dx, dy);
        if (dist < 14.0) {
            entity.setPathIndex(entity.getPathIndex() + 1);
            return;
        }

        SurfaceType surf = TerrainMath.getSurface(map, entity.getX(), entity.getY());
        double baseSpeedMs = tpl.mobility().maxSpeedKmh() / 3.6;
        double terrainMult = switch (surf) {
            case ROAD, BRIDGE -> 1.0;
            case FOREST -> tpl.mobility().forestFactor();
            case SWAMP -> 0.3;
            case WATER -> tpl.mobility().amphibious() ? 0.35 : 0.05;
            case TRENCH -> tpl.mobility().domain() == MobilityDomain.FOOT ? 0.85 : 0.45;
            default -> tpl.mobility().offroadFactor();
        };
        if (tpl.mobility().domain() == MobilityDomain.AIR_ROTARY || tpl.mobility().domain() == MobilityDomain.AIR_FIXED) {
            terrainMult = 1.0;
        }

        double suppPenalty = Math.max(0.25, 1.0 - entity.getSuppression() * 0.65);
        double speed = Math.max(0.4, baseSpeedMs * terrainMult * suppPenalty);
        double step = Math.min(dist, speed * dt);

        double nx = TerrainMath.clamp(entity.getX() + (dx / dist) * step, 5, map.getWidthM() - 5);
        double ny = TerrainMath.clamp(entity.getY() + (dy / dist) * step, 5, map.getHeightM() - 5);
        entity.setX(nx);
        entity.setY(ny);
        boolean isAir = tpl.mobility().domain() == MobilityDomain.AIR_ROTARY || tpl.mobility().domain() == MobilityDomain.AIR_FIXED;
        entity.setZ(TerrainMath.getElevation(map, nx, ny) + (isAir ? tpl.mobility().cruiseAltitudeM() : 0.0));
        entity.setHeadingDeg(Math.toDegrees(Math.atan2(dy, dx)));
        entity.setSpeedMs(speed);
        if (!isAir && tpl.mobility().domain() != MobilityDomain.FOOT) {
            entity.setFuelPct(Math.max(0.0, entity.getFuelPct() - dt * 0.015));
        }
    }

    private void moveDirectlyToward(SimEntity entity, double tx, double ty, double speedMs, double dt, TerrainMap map, UnitTemplate tpl) {
        double dx = tx - entity.getX();
        double dy = ty - entity.getY();
        double dist = Math.hypot(dx, dy);
        if (dist < 1.0) return;
        double step = Math.min(dist, speedMs * dt);
        double nx = TerrainMath.clamp(entity.getX() + (dx / dist) * step, 10, map.getWidthM() - 10);
        double ny = TerrainMath.clamp(entity.getY() + (dy / dist) * step, 10, map.getHeightM() - 10);
        entity.setX(nx);
        entity.setY(ny);
        entity.setZ(TerrainMath.getElevation(map, nx, ny) + tpl.mobility().cruiseAltitudeM());
        entity.setHeadingDeg(Math.toDegrees(Math.atan2(dy, dx)));
        entity.setSpeedMs(speedMs);
    }

    private SimEntity findBestVisibleHostile(
            SimEntity observer, UnitTemplate obsTpl,
            Collection<SimEntity> allEntities,
            Map<String, DetectionContact> factionContacts
    ) {
        if (factionContacts == null || factionContacts.isEmpty()) return null;
        double maxRange = getBestDirectRange(obsTpl);
        if (maxRange <= 0) return null;

        SimEntity best = null;
        double bestDist = maxRange;

        for (DetectionContact c : factionContacts.values()) {
            // Only engage positively identified hostile faction (never fire at unverified civilians!)
            if (observer.getFaction() == Faction.BLUE && !"RED".equals(c.perceivedFaction())) continue;
            if (observer.getFaction() == Faction.RED && !"BLUE".equals(c.perceivedFaction())) continue;

            SimEntity candidate = findById(allEntities, c.entityId());
            if (candidate == null || !candidate.isAlive() || candidate.isDetained()) continue;
            double d = Math.hypot(candidate.getX() - observer.getX(), candidate.getY() - observer.getY());
            if (d < bestDist) {
                bestDist = d;
                best = candidate;
            }
        }
        return best;
    }

    private double getBestDirectRange(UnitTemplate tpl) {
        double r = 0.0;
        for (String wId : tpl.weaponIds()) {
            WeaponDef w = catalog.getWeapon(wId).orElse(null);
            if (w != null && w.category() != WeaponCategory.INDIRECT_ARTILLERY
                    && w.category() != WeaponCategory.INDIRECT_MORTAR && w.category() != WeaponCategory.NON_LETHAL) {
                r = Math.max(r, w.maxRangeM());
            }
        }
        return r;
    }

    private SimEntity findById(Collection<SimEntity> all, String id) {
        for (SimEntity e : all) {
            if (e.getId().equals(id)) return e;
        }
        return null;
    }
}
