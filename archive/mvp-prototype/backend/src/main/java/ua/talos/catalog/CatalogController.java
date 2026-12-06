package ua.talos.catalog;

import org.springframework.web.bind.annotation.*;
import ua.talos.catalog.model.*;

import java.util.List;

@RestController
@RequestMapping("/api/catalog")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    public CatalogBundle getFullCatalog() {
        return catalogService.getBundle();
    }

    @PostMapping("/import")
    public CatalogBundle importCatalog(
            @RequestBody CatalogBundle bundle,
            @RequestParam(defaultValue = "false") boolean replace
    ) {
        return catalogService.importBundle(bundle, replace);
    }

    // Weapons
    @GetMapping("/weapons")
    public List<WeaponDef> listWeapons() {
        return catalogService.getAllWeapons();
    }

    @PostMapping("/weapons")
    public WeaponDef saveWeapon(@RequestBody WeaponDef weapon) {
        return catalogService.saveWeapon(weapon);
    }

    @DeleteMapping("/weapons/{id}")
    public void deleteWeapon(@PathVariable String id) {
        catalogService.deleteWeapon(id);
    }

    // Sensors
    @GetMapping("/sensors")
    public List<SensorDef> listSensors() {
        return catalogService.getAllSensors();
    }

    @PostMapping("/sensors")
    public SensorDef saveSensor(@RequestBody SensorDef sensor) {
        return catalogService.saveSensor(sensor);
    }

    @DeleteMapping("/sensors/{id}")
    public void deleteSensor(@PathVariable String id) {
        catalogService.deleteSensor(id);
    }

    // EW
    @GetMapping("/ew")
    public List<EwDef> listEw() {
        return catalogService.getAllEw();
    }

    @PostMapping("/ew")
    public EwDef saveEw(@RequestBody EwDef ew) {
        return catalogService.saveEw(ew);
    }

    @DeleteMapping("/ew/{id}")
    public void deleteEw(@PathVariable String id) {
        catalogService.deleteEw(id);
    }

    // Unit Templates
    @GetMapping("/templates")
    public List<UnitTemplate> listTemplates() {
        return catalogService.getAllTemplates();
    }

    @PostMapping("/templates")
    public UnitTemplate saveTemplate(@RequestBody UnitTemplate template) {
        return catalogService.saveTemplate(template);
    }

    @DeleteMapping("/templates/{id}")
    public void deleteTemplate(@PathVariable String id) {
        catalogService.deleteTemplate(id);
    }
}
