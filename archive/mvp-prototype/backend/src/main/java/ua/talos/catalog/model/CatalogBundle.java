package ua.talos.catalog.model;

import java.util.List;

public record CatalogBundle(
        List<WeaponDef> weapons,
        List<SensorDef> sensors,
        List<EwDef> ewSystems,
        List<UnitTemplate> templates
) {}
