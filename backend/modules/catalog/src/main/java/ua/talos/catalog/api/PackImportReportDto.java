package ua.talos.catalog.api;

import java.util.List;

public record PackImportReportDto(
        String packName,
        String formatVersion,
        int modelsImported,
        int texturePacksImported,
        int materialPresetsImported,
        int ammoUpserted,
        int weaponsUpserted,
        int sensorsUpserted,
        int commsUpserted,
        int ewUpserted,
        int unitTemplatesUpserted,
        int mapObjectTemplatesUpserted,
        List<String> warnings
) {
    public PackImportReportDto {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }
}
