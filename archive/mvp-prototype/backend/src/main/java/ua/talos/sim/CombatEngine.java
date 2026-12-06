package ua.talos.sim;

import ua.talos.catalog.CatalogService;
import ua.talos.catalog.model.*;
import ua.talos.scenario.model.Faction;
import ua.talos.terrain.TerrainMath;
import ua.talos.terrain.model.*;
import ua.talos.sim.model.*;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class CombatEngine {

    private final CatalogService catalog;
    private int shotsFired = 0;
    private int hitsLanded = 0;

    public CombatEngine(CatalogService catalog) {
        this.catalog = catalog;
    }

    public void resetStats() {
        shotsFired = 0;
        hitsLanded = 0;
    }

    public int getShotsFired() { return shotsFired; }
    public int getHitsLanded() { return hitsLanded; }

    public void updateCooldownsAndSuppression(double dt, Collection<SimEntity> entities) {
        for (SimEntity e : entities) {
            if (!e.isAlive()) continue;
            e.setSuppression(Math.max(0.0, e.getSuppression() - dt * 0.08));
            e.getWeaponCooldowns().replaceAll((k, v) -> Math.max(0.0, v - dt));
        }
    }

    public void tryEngageTarget(
            double simTime,
            TerrainMap map,
            SimEntity shooter,
            SimEntity target,
            List<Projectile> projectiles,
            List<SimEffect> effects,
            AarRecorder aar
    ) {
        if (!shooter.isAlive() || shooter.isDetained() || !target.isAlive() || target.isDetained()) return;
        UnitTemplate shooterTpl = catalog.getTemplate(shooter.getTemplateId()).orElse(null);
        UnitTemplate targetTpl = catalog.getTemplate(target.getTemplateId()).orElse(null);
        if (shooterTpl == null || targetTpl == null || shooterTpl.weaponIds().isEmpty()) return;

        double dist = Math.hypot(target.getX() - shooter.getX(), target.getY() - shooter.getY());
        boolean tgtAir = targetTpl.mobility().domain() == MobilityDomain.AIR_ROTARY || targetTpl.mobility().domain() == MobilityDomain.AIR_FIXED;
        boolean shooterAir = shooterTpl.mobility().domain() == MobilityDomain.AIR_ROTARY || shooterTpl.mobility().domain() == MobilityDomain.AIR_FIXED;

        WeaponDef bestWeapon = null;
        double bestScore = -1.0;

        for (String wId : shooterTpl.weaponIds()) {
            WeaponDef w = catalog.getWeapon(wId).orElse(null);
            if (w == null) continue;
            if (w.category() == WeaponCategory.NON_LETHAL || w.category() == WeaponCategory.INDIRECT_ARTILLERY || w.category() == WeaponCategory.INDIRECT_MORTAR) {
                continue; // indirect fires via FIRE_MISSION; non-lethal via DETAIN
            }
            if (tgtAir && !w.antiAir()) continue;
            if (dist < w.minRangeM() || dist > w.maxRangeM()) continue;
            int ammoLeft = shooter.getAmmo().getOrDefault(wId, 0);
            if (ammoLeft <= 0) continue;
            double cd = shooter.getWeaponCooldowns().getOrDefault(wId, 0.0);
            if (cd > 0.0) continue;

            double tgtArmor = Math.max(targetTpl.armor().frontMm(), targetTpl.armor().sideMm());
            double penScore = (tgtArmor <= 5.0) ? (w.heDamage() + w.rateOfFireRpm() * 0.2) : (w.penetrationMm() >= tgtArmor * 0.7 ? w.penetrationMm() : 1.0);
            if (penScore > bestScore) {
                bestScore = penScore;
                bestWeapon = w;
            }
        }

        if (bestWeapon == null) return;

        // Check LOS for direct fire
        double h1 = shooterAir ? Math.max(25.0, shooterTpl.mobility().cruiseAltitudeM()) : 2.1;
        double h2 = tgtAir ? Math.max(25.0, targetTpl.mobility().cruiseAltitudeM()) : 1.8;
        LosResult los = TerrainMath.checkLineOfSight(map, shooter.getX(), shooter.getY(), h1, target.getX(), target.getY(), h2);
        if (!los.visible()) return;

        // If shooter was disguised DRG and opens fire, reveal!
        if (shooter.isDisguisedAsCivilian() && !shooter.isRevealedHostile()) {
            shooter.setRevealedHostile(true);
            aar.recordLog(new SimLogEntry(simTime, "BORDER", "ALL",
                    "УВАГА! Замаскована група " + shooter.getCallsign() + " відкрила вогонь і розкрила себе!",
                    shooter.getX(), shooter.getY()));
        }

        fireWeaponAtPoint(simTime, map, shooter, bestWeapon, target.getX(), target.getY(), target.getZ(), target.getId(), projectiles, effects);
    }

    public boolean fireIndirectMission(
            double simTime,
            TerrainMap map,
            SimEntity shooter,
            double targetX,
            double targetY,
            String preferredWeaponId,
            List<Projectile> projectiles,
            List<SimEffect> effects,
            AarRecorder aar
    ) {
        UnitTemplate tpl = catalog.getTemplate(shooter.getTemplateId()).orElse(null);
        if (tpl == null) return false;
        double dist = Math.hypot(targetX - shooter.getX(), targetY - shooter.getY());

        WeaponDef indirectWpn = null;
        for (String wId : tpl.weaponIds()) {
            if (preferredWeaponId != null && !preferredWeaponId.isBlank() && !preferredWeaponId.equals(wId)) continue;
            WeaponDef w = catalog.getWeapon(wId).orElse(null);
            if (w == null) continue;
            if (w.category() == WeaponCategory.INDIRECT_MORTAR || w.category() == WeaponCategory.INDIRECT_ARTILLERY || w.category() == WeaponCategory.DRONE_DROP) {
                if (dist >= w.minRangeM() && dist <= w.maxRangeM()
                        && shooter.getAmmo().getOrDefault(wId, 0) > 0
                        && shooter.getWeaponCooldowns().getOrDefault(wId, 0.0) <= 0.0) {
                    indirectWpn = w;
                    break;
                }
            }
        }
        if (indirectWpn == null) return false;

        double cep = indirectWpn.accuracyCepM() * (1.0 + shooter.getSuppression() * 0.8);
        double ang = ThreadLocalRandom.current().nextDouble() * Math.PI * 2;
        double rad = ThreadLocalRandom.current().nextGaussian() * cep * 0.55;
        double impX = TerrainMath.clamp(targetX + Math.cos(ang) * rad, 0, map.getWidthM());
        double impY = TerrainMath.clamp(targetY + Math.sin(ang) * rad, 0, map.getHeightM());
        double impZ = TerrainMath.getElevation(map, impX, impY);

        fireWeaponAtPoint(simTime, map, shooter, indirectWpn, impX, impY, impZ, null, projectiles, effects);
        aar.recordLog(new SimLogEntry(
                simTime, "ARTILLERY", shooter.getFaction().name(),
                shooter.getCallsign() + " веде вогонь (" + indirectWpn.name() + ") по квадрату (" + Math.round(targetX) + ", " + Math.round(targetY) + ")",
                targetX, targetY
        ));
        return true;
    }

    public void fireWeaponAtPoint(
            double simTime,
            TerrainMap map,
            SimEntity shooter,
            WeaponDef weapon,
            double tx, double ty, double tz,
            String targetEntityId,
            List<Projectile> projectiles,
            List<SimEffect> effects
    ) {
        // Consume ammo & set cooldown
        int left = Math.max(0, shooter.getAmmo().getOrDefault(weapon.id(), 0) - 1);
        shooter.getAmmo().put(weapon.id(), left);
        double intervalSec = Math.max(0.35, 60.0 / Math.max(1.0, weapon.rateOfFireRpm()));
        // For rapid small arms, represent a burst per cooldown
        if (weapon.category() == WeaponCategory.DIRECT_FIRE) intervalSec = Math.max(1.2, intervalSec * 5.0);
        shooter.getWeaponCooldowns().put(weapon.id(), intervalSec);

        // Rotate shooter toward target
        shooter.setHeadingDeg(Math.toDegrees(Math.atan2(ty - shooter.getY(), tx - shooter.getX())));
        shotsFired++;

        double dist = Math.hypot(tx - shooter.getX(), ty - shooter.getY());
        double speed = Math.max(40.0, weapon.projectileSpeedMs());
        double flightTime = Math.max(0.18, Math.min(18.0, dist / speed));
        boolean indirect = weapon.category() == WeaponCategory.INDIRECT_MORTAR || weapon.category() == WeaponCategory.INDIRECT_ARTILLERY;
        double arc = indirect ? Math.min(600.0, dist * 0.22) : (weapon.category() == WeaponCategory.ATGM ? 18.0 : 2.0);

        Projectile p = new Projectile();
        p.setId("prj-" + UUID.randomUUID().toString().substring(0, 6));
        p.setShooterId(shooter.getId());
        p.setShooterFaction(shooter.getFaction());
        p.setWeaponId(weapon.id());
        p.setCategory(weapon.category());
        p.setStartX(shooter.getX());
        p.setStartY(shooter.getY());
        p.setStartZ(shooter.getZ() + 1.8);
        p.setX(shooter.getX());
        p.setY(shooter.getY());
        p.setZ(shooter.getZ() + 1.8);
        p.setTargetX(tx);
        p.setTargetY(ty);
        p.setTargetZ(tz + 1.0);
        p.setTargetEntityId(targetEntityId);
        p.setFlightTimeSec(flightTime);
        p.setElapsedSec(0.0);
        p.setArcHeightM(arc);
        projectiles.add(p);

        if (!indirect && weapon.category() != WeaponCategory.DRONE_DROP) {
            effects.add(new SimEffect("eff-" + UUID.randomUUID().toString().substring(0, 6),
                    "TRACER", shooter.getX(), shooter.getY(), shooter.getZ() + 1.8, 4.0, simTime, 0.35));
        }
    }

    public void updateProjectiles(
            double simTime,
            double dt,
            TerrainMap map,
            Collection<SimEntity> entities,
            List<Projectile> projectiles,
            List<SimEffect> effects,
            AarRecorder aar
    ) {
        Iterator<Projectile> it = projectiles.iterator();
        while (it.hasNext()) {
            Projectile p = it.next();
            p.setElapsedSec(p.getElapsedSec() + dt);
            double t = Math.min(1.0, p.getElapsedSec() / Math.max(0.05, p.getFlightTimeSec()));

            p.setX(p.getStartX() + (p.getTargetX() - p.getStartX()) * t);
            p.setY(p.getStartY() + (p.getTargetY() - p.getStartY()) * t);
            double baseZ = p.getStartZ() + (p.getTargetZ() - p.getStartZ()) * t;
            double parabola = 4.0 * p.getArcHeightM() * t * (1.0 - t);
            p.setZ(baseZ + parabola);

            if (t >= 1.0) {
                resolveImpact(simTime, map, p, entities, effects, aar);
                it.remove();
            }
        }
    }

    private void resolveImpact(
            double simTime,
            TerrainMap map,
            Projectile p,
            Collection<SimEntity> entities,
            List<SimEffect> effects,
            AarRecorder aar
    ) {
        WeaponDef w = catalog.getWeapon(p.getWeaponId()).orElse(null);
        if (w == null) return;

        boolean isExplosive = w.splashRadiusM() >= 4.0 || p.getCategory() == WeaponCategory.INDIRECT_ARTILLERY
                || p.getCategory() == WeaponCategory.INDIRECT_MORTAR || p.getCategory() == WeaponCategory.TANK_CANNON
                || p.getCategory() == WeaponCategory.ATGM || p.getCategory() == WeaponCategory.FPV_KAMIKAZE
                || p.getCategory() == WeaponCategory.DRONE_DROP;

        if (isExplosive) {
            String effType = (p.getCategory() == WeaponCategory.INDIRECT_ARTILLERY || p.getCategory() == WeaponCategory.INDIRECT_MORTAR)
                    ? "MORTAR_BURST" : "EXPLOSION";
            effects.add(new SimEffect(
                    "eff-" + UUID.randomUUID().toString().substring(0, 6),
                    effType, p.getTargetX(), p.getTargetY(), p.getTargetZ(),
                    Math.max(8.0, w.splashRadiusM()), simTime, 2.2
            ));
        }

        // Splash / Direct damage evaluation
        double effectiveRadius = Math.max(6.0, w.splashRadiusM());
        for (SimEntity tgt : entities) {
            if (!tgt.isAlive()) continue;
            if (tgt.getId().equals(p.getShooterId())) continue;

            double distToImpact = Math.hypot(tgt.getX() - p.getTargetX(), tgt.getY() - p.getTargetY());
            boolean directTarget = tgt.getId().equals(p.getTargetEntityId());

            if (!directTarget && distToImpact > effectiveRadius) continue;

            UnitTemplate tgtTpl = catalog.getTemplate(tgt.getTemplateId()).orElse(null);
            if (tgtTpl == null) continue;

            // Cover from surface / trench / building
            SurfaceType surf = TerrainMath.getSurface(map, tgt.getX(), tgt.getY());
            double cover = surf.coverBonus;
            BuildingFeature bld = TerrainMath.getBuildingAt(map, tgt.getX(), tgt.getY());
            if (bld != null) cover = Math.max(cover, bld.getCoverFactor());

            double damage = 0.0;
            if (directTarget && distToImpact <= 18.0) {
                // Direct hit probability
                double distShot = Math.hypot(p.getTargetX() - p.getStartX(), p.getTargetY() - p.getStartY());
                double hitProb = w.guided() ? 0.82 : Math.max(0.18, 0.78 - (distShot / Math.max(100.0, w.maxRangeM())) * 0.45);
                if (ThreadLocalRandom.current().nextDouble() <= hitProb) {
                    // Check armor aspect (front/side/rear/top)
                    double aspectArmor = computeAspectArmor(tgt, tgtTpl, p);
                    if (aspectArmor <= 5.0) {
                        damage = w.heDamage() * (1.0 - cover * 0.65);
                    } else if (w.penetrationMm() >= aspectArmor * 0.9) {
                        damage = Math.max(w.heDamage(), 45.0) * (1.0 + Math.min(1.0, (w.penetrationMm() - aspectArmor) / Math.max(20.0, aspectArmor)));
                    } else if (w.penetrationMm() >= aspectArmor * 0.55) {
                        damage = w.heDamage() * 0.35; // partial / mobility damage
                    } else {
                        damage = 2.0; // ricochet / minor spall
                    }
                    hitsLanded++;
                }
            } else if (w.splashRadiusM() > 2.0 && distToImpact <= w.splashRadiusM()) {
                double falloff = 1.0 - (distToImpact / w.splashRadiusM());
                double armorMult = tgtTpl.armor().topMm() > 15.0 ? 0.22 : (tgtTpl.armor().topMm() > 5.0 ? 0.45 : 1.0);
                damage = w.heDamage() * falloff * armorMult * (1.0 - cover * 0.72);
                if (damage > 3.0) hitsLanded++;
            }

            // Suppression always applies in radius
            double suppGain = w.suppressionPower() * (1.0 - Math.min(0.85, distToImpact / (effectiveRadius + 25.0)));
            tgt.setSuppression(Math.min(1.0, tgt.getSuppression() + suppGain));

            if (damage > 0.5) {
                tgt.setHealth(Math.max(0.0, tgt.getHealth() - damage));
                if (tgt.getHealth() <= 0.0 && tgt.isAlive()) {
                    tgt.setAlive(false);
                    tgt.setSpeedMs(0.0);
                    tgt.setStatusText("Знищено");
                    effects.add(new SimEffect(
                            "eff-" + UUID.randomUUID().toString().substring(0, 6),
                            "SMOKE", tgt.getX(), tgt.getY(), tgt.getZ(), 18.0, simTime, 15.0
                    ));
                    aar.recordLog(new SimLogEntry(
                            simTime, "COMBAT", "ALL",
                            tgt.getCallsign() + " (" + tgt.getFaction() + ") знищено вогнем [" + w.name() + "]",
                            tgt.getX(), tgt.getY()
                    ));
                }
            }
        }
    }

    private double computeAspectArmor(SimEntity tgt, UnitTemplate tpl, Projectile p) {
        if (p.getCategory() == WeaponCategory.ATGM || p.getCategory() == WeaponCategory.FPV_KAMIKAZE
                || p.getCategory() == WeaponCategory.DRONE_DROP || p.getCategory() == WeaponCategory.INDIRECT_ARTILLERY
                || p.getCategory() == WeaponCategory.INDIRECT_MORTAR) {
            return tpl.armor().topMm(); // top-attack / plunge
        }
        double incomingDeg = Math.toDegrees(Math.atan2(p.getStartY() - tgt.getY(), p.getStartX() - tgt.getX()));
        double diff = Math.abs(((incomingDeg - tgt.getHeadingDeg() + 540.0) % 360.0) - 180.0);
        if (diff <= 45.0) return tpl.armor().frontMm();
        if (diff >= 135.0) return tpl.armor().rearMm();
        return tpl.armor().sideMm();
    }

    public void checkMinefieldHazard(double simTime, double dt, TerrainMap map, SimEntity entity, List<SimEffect> effects, AarRecorder aar) {
        if (!entity.isAlive() || entity.getSpeedMs() < 0.3) return;
        UnitTemplate tpl = catalog.getTemplate(entity.getTemplateId()).orElse(null);
        if (tpl == null) return;
        if (tpl.mobility().domain() == MobilityDomain.AIR_ROTARY || tpl.mobility().domain() == MobilityDomain.AIR_FIXED) return;

        SurfaceType surf = TerrainMath.getSurface(map, entity.getX(), entity.getY());
        if (surf != SurfaceType.MINEFIELD) return;

        // ~8% chance per second of moving inside a minefield
        if (ThreadLocalRandom.current().nextDouble() < 0.08 * dt) {
            double dmg = tpl.armor().frontMm() > 100 ? 65.0 : 95.0;
            entity.setHealth(Math.max(0.0, entity.getHealth() - dmg));
            entity.setSuppression(Math.min(1.0, entity.getSuppression() + 0.7));
            effects.add(new SimEffect("eff-" + UUID.randomUUID().toString().substring(0, 6),
                    "EXPLOSION", entity.getX(), entity.getY(), entity.getZ(), 16.0, simTime, 2.5));
            if (entity.getHealth() <= 0) {
                entity.setAlive(false);
                entity.setSpeedMs(0);
                entity.setStatusText("Підрив на міні");
            }
            aar.recordLog(new SimLogEntry(simTime, "COMBAT", "ALL",
                    "ПІДРИВ НА МІНІ! " + entity.getCallsign() + " підірвався на мінному полі",
                    entity.getX(), entity.getY()));
        }
    }
}
