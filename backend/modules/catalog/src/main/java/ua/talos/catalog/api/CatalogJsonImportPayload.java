package ua.talos.catalog.api;

import java.util.List;

/**
 * Flexible JSON TTX import payload accepting any subset of the 7 catalog entity lists.
 */
public record CatalogJsonImportPayload(
        String packName,
        List<AmmoDefDto> ammo,
        List<WeaponDefDto> weapons,
        List<SensorDefDto> sensors,
        List<CommsDefDto> comms,
        List<EwDefDto> ew,
        List<UnitTemplateDto> unitTemplates,
        List<MapObjectTemplateDto> mapObjectTemplates
) {
    public CatalogJsonImportPayload {
        ammo = ammo == null ? List.of() : List.copyOf(ammo);
        weapons = weapons == null ? List.of() : List.copyOf(weapons);
        sensors = sensors == null ? List.of() : List.copyOf(sensors);
        comms = comms == null ? List.of() : List.copyOf(comms);
        ew = ew == null ? List.of() : List.copyOf(ew);
        unitTemplates = unitTemplates == null ? List.of() : List.copyOf(unitTemplates);
        mapObjectTemplates = mapObjectTemplates == null ? List.of() : List.copyOf(mapObjectTemplates);
    }
}
