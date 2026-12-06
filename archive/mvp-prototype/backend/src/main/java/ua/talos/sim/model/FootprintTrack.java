package ua.talos.sim.model;

public class FootprintTrack {
    private String id;
    private double x;
    private double y;
    private double headingDeg;
    private double createdSimTime;
    private String sourceEntityId;
    private String sourceFaction;
    private boolean onKss;
    private boolean detectedByBlue;
    private boolean detectedByRed;

    public FootprintTrack() {}

    public FootprintTrack(String id, double x, double y, double headingDeg, double createdSimTime,
                          String sourceEntityId, String sourceFaction, boolean onKss) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.headingDeg = headingDeg;
        this.createdSimTime = createdSimTime;
        this.sourceEntityId = sourceEntityId;
        this.sourceFaction = sourceFaction;
        this.onKss = onKss;
    }

    public String getId() { return id; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getHeadingDeg() { return headingDeg; }
    public double getCreatedSimTime() { return createdSimTime; }
    public String getSourceEntityId() { return sourceEntityId; }
    public String getSourceFaction() { return sourceFaction; }
    public boolean isOnKss() { return onKss; }
    public boolean isDetectedByBlue() { return detectedByBlue; }
    public void setDetectedByBlue(boolean detectedByBlue) { this.detectedByBlue = detectedByBlue; }
    public boolean isDetectedByRed() { return detectedByRed; }
    public void setDetectedByRed(boolean detectedByRed) { this.detectedByRed = detectedByRed; }
}
