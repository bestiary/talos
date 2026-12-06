package ua.talos.gis.api;

import ua.talos.catalog.api.MobilityDomain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Public read & geomathematics interface exposed by the gis-terrain module
 * to scenario and simulation modules.
 */
public interface GisTerrainQueryService {

    List<TerrainMapDto> listMaps();

    Optional<TerrainMapDto> findMapById(UUID mapId);

    ElevationSampleDto sampleElevation(UUID mapId, double lon, double lat);

    LosResultDto computeLos(
            UUID mapId,
            double fromLon,
            double fromLat,
            double fromHeightM,
            double toLon,
            double toLat,
            double toHeightM,
            int samples
    );

    ViewshedResultDto computeViewshed(
            UUID mapId,
            double observerLon,
            double observerLat,
            double observerHeightM,
            double targetHeightM,
            double radiusM,
            int radialRays,
            int rings
    );

    RadioHorizonResultDto computeRadioHorizon(
            UUID mapId,
            double fromLon,
            double fromLat,
            double fromAntennaM,
            double toLon,
            double toLat,
            double toAntennaM,
            double frequencyMhz
    );

    PathResultDto computePath(
            UUID mapId,
            double fromLon,
            double fromLat,
            double toLon,
            double toLat,
            MobilityDomain mobilityDomain,
            double maxSlopeDeg,
            double vehicleWeightTons,
            boolean amphibious,
            boolean avoidMinefields
    );

    List<MapObjectDto> listMapObjects(UUID mapId);

    List<MapSurfacePatchDto> listSurfacePatches(UUID mapId);
}
