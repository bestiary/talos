package ua.talos.catalog.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ua.talos.catalog.api.AmmoDefDto;
import ua.talos.catalog.api.AmmoType;
import ua.talos.catalog.api.CatalogJsonImportPayload;
import ua.talos.catalog.api.CatalogSummaryDto;
import ua.talos.catalog.api.CommsDefDto;
import ua.talos.catalog.api.EwDefDto;
import ua.talos.catalog.api.EwPattern;
import ua.talos.catalog.api.MapObjectCategory;
import ua.talos.catalog.api.MapObjectTemplateDto;
import ua.talos.catalog.api.PackImportReportDto;
import ua.talos.catalog.api.SensorDefDto;
import ua.talos.catalog.api.SensorType;
import ua.talos.catalog.api.UnitCategory;
import ua.talos.catalog.api.UnitTemplateDto;
import ua.talos.catalog.api.WeaponCategory;
import ua.talos.catalog.api.WeaponDefDto;
import ua.talos.catalog.internal.service.CatalogPackService;
import ua.talos.catalog.internal.service.CatalogService;
import ua.talos.shared.api.ValidationException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog")
public class CatalogController {

    private static final MediaType MEDIA_ZIP = MediaType.parseMediaType("application/zip");

    private final CatalogService catalogService;
    private final CatalogPackService packService;

    public CatalogController(CatalogService catalogService, CatalogPackService packService) {
        this.catalogService = catalogService;
        this.packService = packService;
    }

    // ==================== Summary ====================

    @GetMapping("/summary")
    public CatalogSummaryDto summary() {
        return catalogService.getSummary();
    }

    // ==================== Ammo ====================

    @GetMapping("/ammo")
    public List<AmmoDefDto> listAmmo(
            @RequestParam(required = false) AmmoType type,
            @RequestParam(required = false) String q
    ) {
        return catalogService.listAmmo(type, q);
    }

    @GetMapping("/ammo/{id}")
    public AmmoDefDto getAmmo(@PathVariable UUID id) {
        return catalogService.getAmmo(id);
    }

    @PostMapping("/ammo")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public AmmoDefDto createAmmo(@Valid @RequestBody AmmoDefDto body, HttpServletRequest request) {
        return catalogService.createAmmo(body, request.getRemoteAddr());
    }

    @PutMapping("/ammo/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public AmmoDefDto updateAmmo(@PathVariable UUID id, @Valid @RequestBody AmmoDefDto body, HttpServletRequest request) {
        return catalogService.updateAmmo(id, body, request.getRemoteAddr());
    }

    @DeleteMapping("/ammo/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteAmmo(@PathVariable UUID id, HttpServletRequest request) {
        catalogService.deleteAmmo(id, request.getRemoteAddr());
    }

    // ==================== Weapons ====================

    @GetMapping("/weapons")
    public List<WeaponDefDto> listWeapons(
            @RequestParam(required = false) WeaponCategory category,
            @RequestParam(required = false) String q
    ) {
        return catalogService.listWeapons(category, q);
    }

    @GetMapping("/weapons/{id}")
    public WeaponDefDto getWeapon(@PathVariable UUID id) {
        return catalogService.getWeapon(id);
    }

    @PostMapping("/weapons")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public WeaponDefDto createWeapon(@Valid @RequestBody WeaponDefDto body, HttpServletRequest request) {
        return catalogService.createWeapon(body, request.getRemoteAddr());
    }

    @PutMapping("/weapons/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public WeaponDefDto updateWeapon(@PathVariable UUID id, @Valid @RequestBody WeaponDefDto body, HttpServletRequest request) {
        return catalogService.updateWeapon(id, body, request.getRemoteAddr());
    }

    @DeleteMapping("/weapons/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteWeapon(@PathVariable UUID id, HttpServletRequest request) {
        catalogService.deleteWeapon(id, request.getRemoteAddr());
    }

    // ==================== Sensors ====================

    @GetMapping("/sensors")
    public List<SensorDefDto> listSensors(
            @RequestParam(required = false) SensorType type,
            @RequestParam(required = false) String q
    ) {
        return catalogService.listSensors(type, q);
    }

    @GetMapping("/sensors/{id}")
    public SensorDefDto getSensor(@PathVariable UUID id) {
        return catalogService.getSensor(id);
    }

    @PostMapping("/sensors")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public SensorDefDto createSensor(@Valid @RequestBody SensorDefDto body, HttpServletRequest request) {
        return catalogService.createSensor(body, request.getRemoteAddr());
    }

    @PutMapping("/sensors/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public SensorDefDto updateSensor(@PathVariable UUID id, @Valid @RequestBody SensorDefDto body, HttpServletRequest request) {
        return catalogService.updateSensor(id, body, request.getRemoteAddr());
    }

    @DeleteMapping("/sensors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteSensor(@PathVariable UUID id, HttpServletRequest request) {
        catalogService.deleteSensor(id, request.getRemoteAddr());
    }

    // ==================== Comms ====================

    @GetMapping("/comms")
    public List<CommsDefDto> listComms(@RequestParam(required = false) String q) {
        return catalogService.listComms(q);
    }

    @GetMapping("/comms/{id}")
    public CommsDefDto getComms(@PathVariable UUID id) {
        return catalogService.getComms(id);
    }

    @PostMapping("/comms")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public CommsDefDto createComms(@Valid @RequestBody CommsDefDto body, HttpServletRequest request) {
        return catalogService.createComms(body, request.getRemoteAddr());
    }

    @PutMapping("/comms/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public CommsDefDto updateComms(@PathVariable UUID id, @Valid @RequestBody CommsDefDto body, HttpServletRequest request) {
        return catalogService.updateComms(id, body, request.getRemoteAddr());
    }

    @DeleteMapping("/comms/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteComms(@PathVariable UUID id, HttpServletRequest request) {
        catalogService.deleteComms(id, request.getRemoteAddr());
    }

    // ==================== EW ====================

    @GetMapping("/ew")
    public List<EwDefDto> listEw(
            @RequestParam(required = false) EwPattern pattern,
            @RequestParam(required = false) String q
    ) {
        return catalogService.listEw(pattern, q);
    }

    @GetMapping("/ew/{id}")
    public EwDefDto getEw(@PathVariable UUID id) {
        return catalogService.getEw(id);
    }

    @PostMapping("/ew")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public EwDefDto createEw(@Valid @RequestBody EwDefDto body, HttpServletRequest request) {
        return catalogService.createEw(body, request.getRemoteAddr());
    }

    @PutMapping("/ew/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public EwDefDto updateEw(@PathVariable UUID id, @Valid @RequestBody EwDefDto body, HttpServletRequest request) {
        return catalogService.updateEw(id, body, request.getRemoteAddr());
    }

    @DeleteMapping("/ew/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteEw(@PathVariable UUID id, HttpServletRequest request) {
        catalogService.deleteEw(id, request.getRemoteAddr());
    }

    // ==================== Unit Templates ====================

    @GetMapping("/units")
    public List<UnitTemplateDto> listUnits(
            @RequestParam(required = false) UnitCategory category,
            @RequestParam(required = false) String q
    ) {
        return catalogService.listUnits(category, q);
    }

    @GetMapping("/units/{id}")
    public UnitTemplateDto getUnit(@PathVariable UUID id) {
        return catalogService.getUnit(id);
    }

    @PostMapping("/units")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public UnitTemplateDto createUnit(@Valid @RequestBody UnitTemplateDto body, HttpServletRequest request) {
        return catalogService.createUnit(body, request.getRemoteAddr());
    }

    @PutMapping("/units/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public UnitTemplateDto updateUnit(@PathVariable UUID id, @Valid @RequestBody UnitTemplateDto body, HttpServletRequest request) {
        return catalogService.updateUnit(id, body, request.getRemoteAddr());
    }

    @DeleteMapping("/units/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteUnit(@PathVariable UUID id, HttpServletRequest request) {
        catalogService.deleteUnit(id, request.getRemoteAddr());
    }

    // ==================== Map Object Templates ====================

    @GetMapping("/map-objects")
    public List<MapObjectTemplateDto> listMapObjects(
            @RequestParam(required = false) MapObjectCategory category,
            @RequestParam(required = false) String q
    ) {
        return catalogService.listMapObjects(category, q);
    }

    @GetMapping("/map-objects/{id}")
    public MapObjectTemplateDto getMapObject(@PathVariable UUID id) {
        return catalogService.getMapObject(id);
    }

    @PostMapping("/map-objects")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public MapObjectTemplateDto createMapObject(@Valid @RequestBody MapObjectTemplateDto body, HttpServletRequest request) {
        return catalogService.createMapObject(body, request.getRemoteAddr());
    }

    @PutMapping("/map-objects/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public MapObjectTemplateDto updateMapObject(
            @PathVariable UUID id,
            @Valid @RequestBody MapObjectTemplateDto body,
            HttpServletRequest request
    ) {
        return catalogService.updateMapObject(id, body, request.getRemoteAddr());
    }

    @DeleteMapping("/map-objects/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public void deleteMapObject(@PathVariable UUID id, HttpServletRequest request) {
        catalogService.deleteMapObject(id, request.getRemoteAddr());
    }

    // ==================== Packs & JSON TTX Import ====================

    @GetMapping("/packs/export")
    public ResponseEntity<byte[]> exportPack(
            @RequestParam(defaultValue = "true") boolean includeAssets,
            @RequestParam(defaultValue = "talos-catalog-pack") String packName
    ) {
        String safeName = CatalogPackService.sanitizePackName(packName);
        byte[] zipBytes = packService.exportPack(includeAssets, safeName);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(safeName + ".talos-pack.zip", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MEDIA_ZIP)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(zipBytes);
    }

    @PostMapping(value = "/packs/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public PackImportReportDto importPack(
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request
    ) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("EMPTY_PACK", "Uploaded .talos-pack.zip file is empty");
        }
        try {
            return packService.importPack(file.getBytes(), request.getRemoteAddr());
        } catch (IOException ex) {
            throw new ValidationException("FILE_READ_ERROR", "Failed to read uploaded .talos-pack.zip file");
        }
    }

    @PostMapping("/import/json")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public PackImportReportDto importJson(
            @Valid @RequestBody CatalogJsonImportPayload payload,
            HttpServletRequest request
    ) {
        return packService.importJson(payload, request.getRemoteAddr());
    }
}
