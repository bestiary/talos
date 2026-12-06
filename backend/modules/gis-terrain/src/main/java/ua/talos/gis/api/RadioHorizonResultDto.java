package ua.talos.gis.api;

public record RadioHorizonResultDto(
        boolean linkClear,
        double distanceM,
        double radioHorizonM,
        double worstFresnelClearanceRatio,
        double terrainClearanceMinM,
        boolean losVisible
) {
}
