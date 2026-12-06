package ua.talos.catalog.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Public read interface exposed by the catalog module to gis-terrain, scenario, and simulation.
 */
public interface CatalogQueryService {

    Optional<UnitTemplateDto> findUnitTemplateById(UUID id);

    Optional<MapObjectTemplateDto> findMapObjectTemplateById(UUID id);

    Optional<WeaponDefDto> findWeaponById(UUID id);

    Optional<AmmoDefDto> findAmmoById(UUID id);

    Optional<SensorDefDto> findSensorById(UUID id);

    Optional<CommsDefDto> findCommsById(UUID id);

    Optional<EwDefDto> findEwById(UUID id);

    List<MapObjectTemplateDto> listMapObjectTemplates();

    List<UnitTemplateDto> listUnitTemplates();
}
