package ua.talos.sim.model;

import ua.talos.scenario.model.Faction;

import java.util.*;

public class SimEntity {
    private String id;
    private String callsign;
    private String templateId;
    private Faction faction;
    private String parentId;
    private String seatRole;

    private double x;
    private double y;
    private double z;
    private double headingDeg;
    private double speedMs;

    private double health;
    private double maxHealth;
    private double suppression; // 0..1
    private double morale = 1.0;
    private double fuelPct = 100.0;
    private double batteryPct = 100.0;

    private boolean alive = true;
    private boolean detained = false;
    private boolean disguisedAsCivilian = false;
    private boolean isViolator = false;
    private boolean revealedHostile = false;
    private boolean inCover = false;
    private boolean underEwJamming = false;
    private boolean commsConnected = true;

    private Map<String, Integer> ammo = new LinkedHashMap<>();
    private Map<String, Double> weaponCooldowns = new HashMap<>();

    private SimOrder currentOrder = SimOrder.none();
    private List<double[]> currentPath = new ArrayList<>();
    private int pathIndex = 0;
    private double originX;
    private double originY;
    private double lastFootprintX;
    private double lastFootprintY;
    private double orbitAngleRad;
    private double uavGimbalYawDeg;
    private double uavGimbalPitchDeg = -38.0;
    private String statusText = "Готовий";

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getCallsign() { return callsign; }
    public void setCallsign(String callsign) { this.callsign = callsign; }
    public String getTemplateId() { return templateId; }
    public void setTemplateId(String templateId) { this.templateId = templateId; }
    public Faction getFaction() { return faction; }
    public void setFaction(Faction faction) { this.faction = faction; }
    public String getParentId() { return parentId; }
    public void setParentId(String parentId) { this.parentId = parentId; }
    public String getSeatRole() { return seatRole; }
    public void setSeatRole(String seatRole) { this.seatRole = seatRole; }
    public double getX() { return x; }
    public void setX(double x) { this.x = x; }
    public double getY() { return y; }
    public void setY(double y) { this.y = y; }
    public double getZ() { return z; }
    public void setZ(double z) { this.z = z; }
    public double getHeadingDeg() { return headingDeg; }
    public void setHeadingDeg(double headingDeg) { this.headingDeg = headingDeg; }
    public double getSpeedMs() { return speedMs; }
    public void setSpeedMs(double speedMs) { this.speedMs = speedMs; }
    public double getHealth() { return health; }
    public void setHealth(double health) { this.health = health; }
    public double getMaxHealth() { return maxHealth; }
    public void setMaxHealth(double maxHealth) { this.maxHealth = maxHealth; }
    public double getSuppression() { return suppression; }
    public void setSuppression(double suppression) { this.suppression = suppression; }
    public double getMorale() { return morale; }
    public void setMorale(double morale) { this.morale = morale; }
    public double getFuelPct() { return fuelPct; }
    public void setFuelPct(double fuelPct) { this.fuelPct = fuelPct; }
    public double getBatteryPct() { return batteryPct; }
    public void setBatteryPct(double batteryPct) { this.batteryPct = batteryPct; }
    public boolean isAlive() { return alive; }
    public void setAlive(boolean alive) { this.alive = alive; }
    public boolean isDetained() { return detained; }
    public void setDetained(boolean detained) { this.detained = detained; }
    public boolean isDisguisedAsCivilian() { return disguisedAsCivilian; }
    public void setDisguisedAsCivilian(boolean disguisedAsCivilian) { this.disguisedAsCivilian = disguisedAsCivilian; }
    public boolean isViolator() { return isViolator; }
    public void setViolator(boolean violator) { isViolator = violator; }
    public boolean isRevealedHostile() { return revealedHostile; }
    public void setRevealedHostile(boolean revealedHostile) { this.revealedHostile = revealedHostile; }
    public boolean isInCover() { return inCover; }
    public void setInCover(boolean inCover) { this.inCover = inCover; }
    public boolean isUnderEwJamming() { return underEwJamming; }
    public void setUnderEwJamming(boolean underEwJamming) { this.underEwJamming = underEwJamming; }
    public boolean isCommsConnected() { return commsConnected; }
    public void setCommsConnected(boolean commsConnected) { this.commsConnected = commsConnected; }
    public Map<String, Integer> getAmmo() { return ammo; }
    public void setAmmo(Map<String, Integer> ammo) { this.ammo = ammo; }
    public Map<String, Double> getWeaponCooldowns() { return weaponCooldowns; }
    public void setWeaponCooldowns(Map<String, Double> weaponCooldowns) { this.weaponCooldowns = weaponCooldowns; }
    public SimOrder getCurrentOrder() { return currentOrder; }
    public void setCurrentOrder(SimOrder currentOrder) { this.currentOrder = currentOrder; }
    public List<double[]> getCurrentPath() { return currentPath; }
    public void setCurrentPath(List<double[]> currentPath) { this.currentPath = currentPath; }
    public int getPathIndex() { return pathIndex; }
    public void setPathIndex(int pathIndex) { this.pathIndex = pathIndex; }
    public double getOriginX() { return originX; }
    public void setOriginX(double originX) { this.originX = originX; }
    public double getOriginY() { return originY; }
    public void setOriginY(double originY) { this.originY = originY; }
    public double getLastFootprintX() { return lastFootprintX; }
    public void setLastFootprintX(double lastFootprintX) { this.lastFootprintX = lastFootprintX; }
    public double getLastFootprintY() { return lastFootprintY; }
    public void setLastFootprintY(double lastFootprintY) { this.lastFootprintY = lastFootprintY; }
    public double getOrbitAngleRad() { return orbitAngleRad; }
    public void setOrbitAngleRad(double orbitAngleRad) { this.orbitAngleRad = orbitAngleRad; }
    public double getUavGimbalYawDeg() { return uavGimbalYawDeg; }
    public void setUavGimbalYawDeg(double uavGimbalYawDeg) { this.uavGimbalYawDeg = uavGimbalYawDeg; }
    public double getUavGimbalPitchDeg() { return uavGimbalPitchDeg; }
    public void setUavGimbalPitchDeg(double uavGimbalPitchDeg) { this.uavGimbalPitchDeg = uavGimbalPitchDeg; }
    public String getStatusText() { return statusText; }
    public void setStatusText(String statusText) { this.statusText = statusText; }
}
