package ua.talos.symbology.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Public read/validation interface exposed by the symbology module to catalog, gis-terrain, and scenario.
 */
public interface SymbologyQueryService {

    Sidc20 validateSidc(String sidc20);

    Optional<SavedSymbolDto> findSavedSymbolById(UUID id);
}
