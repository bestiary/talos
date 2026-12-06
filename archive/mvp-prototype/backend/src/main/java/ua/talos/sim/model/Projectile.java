package ua.talos.sim.model;

import ua.talos.catalog.model.WeaponCategory;
import ua.talos.scenario.model.Faction;

public class Projectile {
    private String id;
    private String shooterId;
    private Faction shooterFaction;
    private String weaponId;
    private WeaponCategory category;
    private double startX, startY, startZ;
    private double x, y, z;
    private double targetX, targetY, targetZ;
    private String targetEntityId;
    private double flightTimeSec;
    private double elapsedSec;
    private double arcHeightM;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getShooterId() { return shooterId; }
    public void setShooterId(String shooterId) { this.shooterId = shooterId; }
    public Faction getShooterFaction() { return shooterFaction; }
    public void setShooterFaction(Faction shooterFaction) { this.shooterFaction = shooterFaction; }
    public String getWeaponId() { return weaponId; }
    public void setWeaponId(String weaponId) { this.weaponId = weaponId; }
    public WeaponCategory getCategory() { return category; }
    public void setCategory(WeaponCategory category) { this.category = category; }
    public double getStartX() { return startX; }
    public void setStartX(double startX) { this.startX = startX; }
    public double getStartY() { return startY; }
    public void setStartY(double startY) { this.startY = startY; }
    public double getStartZ() { return startZ; }
    public void setStartZ(double startZ) { this.startZ = startZ; }
    public double getX() { return x; }
    public void setX(double x) { this.x = x; }
    public double getY() { return y; }
    public void setY(double y) { this.y = y; }
    public double getZ() { return z; }
    public void setZ(double z) { this.z = z; }
    public double getTargetX() { return targetX; }
    public void setTargetX(double targetX) { this.targetX = targetX; }
    public double getTargetY() { return targetY; }
    public void setTargetY(double targetY) { this.targetY = targetY; }
    public double getTargetZ() { return targetZ; }
    public void setTargetZ(double targetZ) { this.targetZ = targetZ; }
    public String getTargetEntityId() { return targetEntityId; }
    public void setTargetEntityId(String targetEntityId) { this.targetEntityId = targetEntityId; }
    public double getFlightTimeSec() { return flightTimeSec; }
    public void setFlightTimeSec(double flightTimeSec) { this.flightTimeSec = flightTimeSec; }
    public double getElapsedSec() { return elapsedSec; }
    public void setElapsedSec(double elapsedSec) { this.elapsedSec = elapsedSec; }
    public double getArcHeightM() { return arcHeightM; }
    public void setArcHeightM(double arcHeightM) { this.arcHeightM = arcHeightM; }
}
