package ua.talos.catalog.api;

public record CatalogSummaryDto(
        long ammoCount,
        long weaponCount,
        long sensorCount,
        long commsCount,
        long ewCount,
        long unitTemplateCount,
        long mapObjectTemplateCount
) {
}
