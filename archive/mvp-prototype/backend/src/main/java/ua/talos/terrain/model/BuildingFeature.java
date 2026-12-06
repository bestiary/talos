package ua.talos.terrain.model;

public class BuildingFeature {
    private String id;
    private String name;
    private double x;
    private double y;
    private double widthM;
    private double lengthM;
    private double heightM;
    private double rotationDeg;
    private String kind; // HOUSE, WAREHOUSE, TOWER, CHECKPOINT, BUNKER
    private double coverFactor;
    private boolean intact = true;

    public BuildingFeature() {}

    public BuildingFeature(String id, String name, double x, double y, double widthM, double lengthM, double heightM,
                           double rotationDeg, String kind, double coverFactor) {
        this.id = id;
        this.name = name;
        this.x = x;
        this.y = y;
        this.widthM = widthM;
        this.lengthM = lengthM;
        this.heightM = heightM;
        this.rotationDeg = rotationDeg;
        this.kind = kind;
        this.coverFactor = coverFactor;
        this.intact = true;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public double getX() { return x; }
    public void setX(double x) { this.x = x; }
    public double getY() { return y; }
    public void setY(double y) { this.y = y; }
    public double getWidthM() { return widthM; }
    public void setWidthM(double widthM) { this.widthM = widthM; }
    public double getLengthM() { return lengthM; }
    public void setLengthM(double lengthM) { this.lengthM = lengthM; }
    public double getHeightM() { return heightM; }
    public void setHeightM(double heightM) { this.heightM = heightM; }
    public double getRotationDeg() { return rotationDeg; }
    public void setRotationDeg(double rotationDeg) { this.rotationDeg = rotationDeg; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public double getCoverFactor() { return coverFactor; }
    public void setCoverFactor(double coverFactor) { this.coverFactor = coverFactor; }
    public boolean isIntact() { return intact; }
    public void setIntact(boolean intact) { this.intact = intact; }
}
