package ua.talos.terrain.model;

import java.util.ArrayList;
import java.util.List;

public class TerrainMap {
    private String id;
    private String name;
    private String description;
    private String regionType;
    private int gridWidth;
    private int gridHeight;
    private double cellSizeM;
    private double originLat;
    private double originLon;
    private double[] elevations;
    private int[] surfaces;
    private List<BuildingFeature> buildings = new ArrayList<>();
    private List<SensorTrapFeature> sensorTraps = new ArrayList<>();
    private String overlayImageDataUrl;
    private double overlayOpacity = 0.5;

    public double getWidthM() {
        return (gridWidth - 1) * cellSizeM;
    }

    public double getHeightM() {
        return (gridHeight - 1) * cellSizeM;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getRegionType() { return regionType; }
    public void setRegionType(String regionType) { this.regionType = regionType; }
    public int getGridWidth() { return gridWidth; }
    public void setGridWidth(int gridWidth) { this.gridWidth = gridWidth; }
    public int getGridHeight() { return gridHeight; }
    public void setGridHeight(int gridHeight) { this.gridHeight = gridHeight; }
    public double getCellSizeM() { return cellSizeM; }
    public void setCellSizeM(double cellSizeM) { this.cellSizeM = cellSizeM; }
    public double getOriginLat() { return originLat; }
    public void setOriginLat(double originLat) { this.originLat = originLat; }
    public double getOriginLon() { return originLon; }
    public void setOriginLon(double originLon) { this.originLon = originLon; }
    public double[] getElevations() { return elevations; }
    public void setElevations(double[] elevations) { this.elevations = elevations; }
    public int[] getSurfaces() { return surfaces; }
    public void setSurfaces(int[] surfaces) { this.surfaces = surfaces; }
    public List<BuildingFeature> getBuildings() { return buildings; }
    public void setBuildings(List<BuildingFeature> buildings) { this.buildings = buildings != null ? buildings : new ArrayList<>(); }
    public List<SensorTrapFeature> getSensorTraps() { return sensorTraps; }
    public void setSensorTraps(List<SensorTrapFeature> sensorTraps) { this.sensorTraps = sensorTraps != null ? sensorTraps : new ArrayList<>(); }
    public String getOverlayImageDataUrl() { return overlayImageDataUrl; }
    public void setOverlayImageDataUrl(String overlayImageDataUrl) { this.overlayImageDataUrl = overlayImageDataUrl; }
    public double getOverlayOpacity() { return overlayOpacity; }
    public void setOverlayOpacity(double overlayOpacity) { this.overlayOpacity = overlayOpacity; }
}
