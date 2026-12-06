package ua.talos.terrain.model;

public record GeoImportRequest(
        String name,
        String description,
        int gridWidth,
        int gridHeight,
        double cellSizeM,
        double originLat,
        double originLon,
        double minElevationM,
        double maxElevationM,
        String asciiDem,          // Optional ESRI ASCII Grid (.asc)
        double[] heightGrid,      // Optional normalized/raw grid from PNG heightmap
        String geoJson,           // Optional OSM/QGIS GeoJSON (roads, forests, water, buildings, kss)
        String overlayImageDataUrl,
        double overlayOpacity
) {}
