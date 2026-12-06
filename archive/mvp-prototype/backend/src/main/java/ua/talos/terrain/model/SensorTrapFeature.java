package ua.talos.terrain.model;

public class SensorTrapFeature {
    private String id;
    private String name;
    private String faction; // BLUE or RED
    private double x;
    private double y;
    private double radiusM;
    private String sensorType; // CAMERA_TRAP, SEISMIC
    private boolean active = true;

    public SensorTrapFeature() {}

    public SensorTrapFeature(String id, String name, String faction, double x, double y, double radiusM, String sensorType) {
        this.id = id;
        this.name = name;
        this.faction = faction;
        this.x = x;
        this.y = y;
        this.radiusM = radiusM;
        this.sensorType = sensorType;
        this.active = true;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getFaction() { return faction; }
    public void setFaction(String faction) { this.faction = faction; }
    public double getX() { return x; }
    public void setX(double x) { this.x = x; }
    public double getY() { return y; }
    public void setY(double y) { this.y = y; }
    public double getRadiusM() { return radiusM; }
    public void setRadiusM(double radiusM) { this.radiusM = radiusM; }
    public String getSensorType() { return sensorType; }
    public void setSensorType(String sensorType) { this.sensorType = sensorType; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
