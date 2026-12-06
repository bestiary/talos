package ua.talos.catalog.internal.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.assets.api.AssetsQueryService;
import ua.talos.assets.api.MaterialPresetDto;
import ua.talos.catalog.api.AmmoDefDto;
import ua.talos.catalog.api.AmmoLoadoutEntry;
import ua.talos.catalog.api.AmmoType;
import ua.talos.catalog.api.ArmorProfile;
import ua.talos.catalog.api.CatalogQueryService;
import ua.talos.catalog.api.CatalogSummaryDto;
import ua.talos.catalog.api.CommsDefDto;
import ua.talos.catalog.api.EquipmentSlots;
import ua.talos.catalog.api.EwDefDto;
import ua.talos.catalog.api.EwPattern;
import ua.talos.catalog.api.GuidanceType;
import ua.talos.catalog.api.MapObjectCategory;
import ua.talos.catalog.api.MapObjectPhysics;
import ua.talos.catalog.api.MapObjectTemplateDto;
import ua.talos.catalog.api.MobilityProfile;
import ua.talos.catalog.api.PenetrationPoint;
import ua.talos.catalog.api.SensorDefDto;
import ua.talos.catalog.api.SensorSlotEntry;
import ua.talos.catalog.api.SensorType;
import ua.talos.catalog.api.UnitCapabilities;
import ua.talos.catalog.api.UnitCategory;
import ua.talos.catalog.api.UnitTemplateDto;
import ua.talos.catalog.api.VectorStyle;
import ua.talos.catalog.api.WeaponCategory;
import ua.talos.catalog.api.WeaponDefDto;
import ua.talos.catalog.api.WeaponSlotEntry;
import ua.talos.catalog.internal.persistence.AmmoDefEntity;
import ua.talos.catalog.internal.persistence.AmmoDefRepository;
import ua.talos.catalog.internal.persistence.CommsDefEntity;
import ua.talos.catalog.internal.persistence.CommsDefRepository;
import ua.talos.catalog.internal.persistence.EwDefEntity;
import ua.talos.catalog.internal.persistence.EwDefRepository;
import ua.talos.catalog.internal.persistence.MapObjectTemplateEntity;
import ua.talos.catalog.internal.persistence.MapObjectTemplateRepository;
import ua.talos.catalog.internal.persistence.SensorDefEntity;
import ua.talos.catalog.internal.persistence.SensorDefRepository;
import ua.talos.catalog.internal.persistence.UnitTemplateEntity;
import ua.talos.catalog.internal.persistence.UnitTemplateRepository;
import ua.talos.catalog.internal.persistence.WeaponDefEntity;
import ua.talos.catalog.internal.persistence.WeaponDefRepository;
import ua.talos.shared.api.AuditLogRequestedEvent;
import ua.talos.shared.api.AuthenticatedUser;
import ua.talos.shared.api.ConflictException;
import ua.talos.shared.api.CurrentUserProvider;
import ua.talos.shared.api.ResourceNotFoundException;
import ua.talos.shared.api.ValidationException;
import ua.talos.symbology.api.SymbologyQueryService;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class CatalogService implements CatalogQueryService {

    private final AmmoDefRepository ammoRepo;
    private final WeaponDefRepository weaponRepo;
    private final SensorDefRepository sensorRepo;
    private final CommsDefRepository commsRepo;
    private final EwDefRepository ewRepo;
    private final UnitTemplateRepository unitRepo;
    private final MapObjectTemplateRepository mapObjectRepo;
    private final SymbologyQueryService symbologyQueryService;
    private final AssetsQueryService assetsQueryService;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;

    public CatalogService(
            AmmoDefRepository ammoRepo,
            WeaponDefRepository weaponRepo,
            SensorDefRepository sensorRepo,
            CommsDefRepository commsRepo,
            EwDefRepository ewRepo,
            UnitTemplateRepository unitRepo,
            MapObjectTemplateRepository mapObjectRepo,
            SymbologyQueryService symbologyQueryService,
            AssetsQueryService assetsQueryService,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher
    ) {
        this.ammoRepo = ammoRepo;
        this.weaponRepo = weaponRepo;
        this.sensorRepo = sensorRepo;
        this.commsRepo = commsRepo;
        this.ewRepo = ewRepo;
        this.unitRepo = unitRepo;
        this.mapObjectRepo = mapObjectRepo;
        this.symbologyQueryService = symbologyQueryService;
        this.assetsQueryService = assetsQueryService;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
    }

    // ==================== CatalogQueryService (Public Module API) ====================

    @Override
    @Transactional(readOnly = true)
    public Optional<UnitTemplateDto> findUnitTemplateById(UUID id) {
        return unitRepo.findById(id).map(CatalogService::toUnitDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MapObjectTemplateDto> findMapObjectTemplateById(UUID id) {
        return mapObjectRepo.findById(id).map(CatalogService::toMapObjectDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WeaponDefDto> findWeaponById(UUID id) {
        return weaponRepo.findById(id).map(CatalogService::toWeaponDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AmmoDefDto> findAmmoById(UUID id) {
        return ammoRepo.findById(id).map(CatalogService::toAmmoDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SensorDefDto> findSensorById(UUID id) {
        return sensorRepo.findById(id).map(CatalogService::toSensorDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CommsDefDto> findCommsById(UUID id) {
        return commsRepo.findById(id).map(CatalogService::toCommsDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<EwDefDto> findEwById(UUID id) {
        return ewRepo.findById(id).map(CatalogService::toEwDto);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MapObjectTemplateDto> listMapObjectTemplates() {
        return mapObjectRepo.findAllByOrderByCodeAsc().stream()
                .map(CatalogService::toMapObjectDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UnitTemplateDto> listUnitTemplates() {
        return unitRepo.findAllByOrderByCodeAsc().stream()
                .map(CatalogService::toUnitDto)
                .toList();
    }

    // ==================== Summary ====================

    @Transactional(readOnly = true)
    public CatalogSummaryDto getSummary() {
        return new CatalogSummaryDto(
                ammoRepo.count(),
                weaponRepo.count(),
                sensorRepo.count(),
                commsRepo.count(),
                ewRepo.count(),
                unitRepo.count(),
                mapObjectRepo.count()
        );
    }

    // ==================== Ammo ====================

    @Transactional(readOnly = true)
    public List<AmmoDefDto> listAmmo(AmmoType type, String query) {
        String q = normalize(query);
        return ammoRepo.findAllByOrderByCodeAsc().stream()
                .filter(e -> type == null || e.getAmmoType() == type)
                .filter(e -> matchesQuery(e.getCode(), e.getName(), e.getDescription(), e.getTags(), q))
                .map(CatalogService::toAmmoDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public AmmoDefDto getAmmo(UUID id) {
        return ammoRepo.findById(id)
                .map(CatalogService::toAmmoDto)
                .orElseThrow(() -> new ResourceNotFoundException("AMMO_NOT_FOUND", "Ammo definition not found: " + id));
    }

    @Transactional
    public AmmoDefDto createAmmo(AmmoDefDto input, String ipAddress) {
        String code = requireValidCode(input.code());
        if (ammoRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Ammo with code already exists: " + code);
        }
        String name = requireValidName(input.name());
        validateAmmoFields(input);
        Instant now = Instant.now();

        AmmoDefEntity saved = ammoRepo.save(new AmmoDefEntity(
                UUID.randomUUID(),
                code,
                name,
                blankToNull(input.description()),
                input.caliberMm(),
                input.ammoType() == null ? AmmoType.HE : input.ammoType(),
                input.muzzleVelocityMs(),
                input.weightKg(),
                sanitizePenetrationCurve(input.penetrationCurve()),
                input.blastRadiusM(),
                input.fragRadiusM(),
                input.smokeDurationSec(),
                input.smokeRadiusM(),
                input.damageHp(),
                input.nonLethal(),
                sanitizeTags(input.tags()),
                now
        ));

        emitAudit("CATALOG_AMMO_CREATED", "AMMO_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toAmmoDto(saved);
    }

    @Transactional
    public AmmoDefDto updateAmmo(UUID id, AmmoDefDto input, String ipAddress) {
        AmmoDefEntity entity = ammoRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("AMMO_NOT_FOUND", "Ammo definition not found: " + id));

        String code = (input.code() != null && !input.code().isBlank())
                ? requireValidCode(input.code())
                : entity.getCode();
        if (!code.equals(entity.getCode()) && ammoRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Ammo with code already exists: " + code);
        }
        String name = (input.name() != null && !input.name().isBlank())
                ? requireValidName(input.name())
                : entity.getName();
        validateAmmoFields(input);

        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(blankToNull(input.description()));
        entity.setCaliberMm(input.caliberMm());
        if (input.ammoType() != null) {
            entity.setAmmoType(input.ammoType());
        }
        entity.setMuzzleVelocityMs(input.muzzleVelocityMs());
        entity.setWeightKg(input.weightKg());
        entity.setPenetrationCurve(sanitizePenetrationCurve(input.penetrationCurve()));
        entity.setBlastRadiusM(input.blastRadiusM());
        entity.setFragRadiusM(input.fragRadiusM());
        entity.setSmokeDurationSec(input.smokeDurationSec());
        entity.setSmokeRadiusM(input.smokeRadiusM());
        entity.setDamageHp(input.damageHp());
        entity.setNonLethal(input.nonLethal());
        entity.setTags(sanitizeTags(input.tags()));
        entity.setUpdatedAt(Instant.now());

        AmmoDefEntity saved = ammoRepo.save(entity);
        emitAudit("CATALOG_AMMO_UPDATED", "AMMO_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toAmmoDto(saved);
    }

    @Transactional
    public void deleteAmmo(UUID id, String ipAddress) {
        AmmoDefEntity entity = ammoRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("AMMO_NOT_FOUND", "Ammo definition not found: " + id));
        ammoRepo.delete(entity);
        emitAudit("CATALOG_AMMO_DELETED", "AMMO_DEF", id.toString(),
                Map.of("code", entity.getCode(), "name", entity.getName()), ipAddress);
    }

    // ==================== Weapons ====================

    @Transactional(readOnly = true)
    public List<WeaponDefDto> listWeapons(WeaponCategory category, String query) {
        String q = normalize(query);
        return weaponRepo.findAllByOrderByCodeAsc().stream()
                .filter(e -> category == null || e.getCategory() == category)
                .filter(e -> matchesQuery(e.getCode(), e.getName(), e.getDescription(), e.getTags(), q))
                .map(CatalogService::toWeaponDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public WeaponDefDto getWeapon(UUID id) {
        return weaponRepo.findById(id)
                .map(CatalogService::toWeaponDto)
                .orElseThrow(() -> new ResourceNotFoundException("WEAPON_NOT_FOUND", "Weapon definition not found: " + id));
    }

    @Transactional
    public WeaponDefDto createWeapon(WeaponDefDto input, String ipAddress) {
        String code = requireValidCode(input.code());
        if (weaponRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Weapon with code already exists: " + code);
        }
        String name = requireValidName(input.name());
        validateWeaponFields(input);
        Instant now = Instant.now();

        WeaponDefEntity saved = weaponRepo.save(new WeaponDefEntity(
                UUID.randomUUID(),
                code,
                name,
                blankToNull(input.description()),
                input.category() == null ? WeaponCategory.SMALL_ARMS : input.category(),
                input.guidanceType() == null ? GuidanceType.MANUAL : input.guidanceType(),
                sanitizeUuidList(input.compatibleAmmoIds()),
                input.minRangeM(),
                input.effectiveRangeM(),
                input.maxRangeM(),
                input.rateOfFireRpm(),
                Math.max(1, input.burstSize()),
                input.reloadTimeSec(),
                input.cepM(),
                input.stabilized(),
                input.indirectFire(),
                input.projectileFlightSpeedMs(),
                sanitizeTags(input.tags()),
                now
        ));

        emitAudit("CATALOG_WEAPON_CREATED", "WEAPON_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toWeaponDto(saved);
    }

    @Transactional
    public WeaponDefDto updateWeapon(UUID id, WeaponDefDto input, String ipAddress) {
        WeaponDefEntity entity = weaponRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("WEAPON_NOT_FOUND", "Weapon definition not found: " + id));

        String code = (input.code() != null && !input.code().isBlank())
                ? requireValidCode(input.code())
                : entity.getCode();
        if (!code.equals(entity.getCode()) && weaponRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Weapon with code already exists: " + code);
        }
        String name = (input.name() != null && !input.name().isBlank())
                ? requireValidName(input.name())
                : entity.getName();
        validateWeaponFields(input);

        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(blankToNull(input.description()));
        if (input.category() != null) {
            entity.setCategory(input.category());
        }
        if (input.guidanceType() != null) {
            entity.setGuidanceType(input.guidanceType());
        }
        entity.setCompatibleAmmoIds(sanitizeUuidList(input.compatibleAmmoIds()));
        entity.setMinRangeM(input.minRangeM());
        entity.setEffectiveRangeM(input.effectiveRangeM());
        entity.setMaxRangeM(input.maxRangeM());
        entity.setRateOfFireRpm(input.rateOfFireRpm());
        entity.setBurstSize(Math.max(1, input.burstSize()));
        entity.setReloadTimeSec(input.reloadTimeSec());
        entity.setCepM(input.cepM());
        entity.setStabilized(input.stabilized());
        entity.setIndirectFire(input.indirectFire());
        entity.setProjectileFlightSpeedMs(input.projectileFlightSpeedMs());
        entity.setTags(sanitizeTags(input.tags()));
        entity.setUpdatedAt(Instant.now());

        WeaponDefEntity saved = weaponRepo.save(entity);
        emitAudit("CATALOG_WEAPON_UPDATED", "WEAPON_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toWeaponDto(saved);
    }

    @Transactional
    public void deleteWeapon(UUID id, String ipAddress) {
        WeaponDefEntity entity = weaponRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("WEAPON_NOT_FOUND", "Weapon definition not found: " + id));
        weaponRepo.delete(entity);
        emitAudit("CATALOG_WEAPON_DELETED", "WEAPON_DEF", id.toString(),
                Map.of("code", entity.getCode(), "name", entity.getName()), ipAddress);
    }

    // ==================== Sensors ====================

    @Transactional(readOnly = true)
    public List<SensorDefDto> listSensors(SensorType type, String query) {
        String q = normalize(query);
        return sensorRepo.findAllByOrderByCodeAsc().stream()
                .filter(e -> type == null || e.getSensorType() == type)
                .filter(e -> matchesQuery(e.getCode(), e.getName(), e.getDescription(), e.getTags(), q))
                .map(CatalogService::toSensorDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public SensorDefDto getSensor(UUID id) {
        return sensorRepo.findById(id)
                .map(CatalogService::toSensorDto)
                .orElseThrow(() -> new ResourceNotFoundException("SENSOR_NOT_FOUND", "Sensor definition not found: " + id));
    }

    @Transactional
    public SensorDefDto createSensor(SensorDefDto input, String ipAddress) {
        String code = requireValidCode(input.code());
        if (sensorRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Sensor with code already exists: " + code);
        }
        String name = requireValidName(input.name());
        validateSensorFields(input);
        Instant now = Instant.now();

        SensorDefEntity saved = sensorRepo.save(new SensorDefEntity(
                UUID.randomUUID(),
                code,
                name,
                blankToNull(input.description()),
                input.sensorType() == null ? SensorType.OPTICAL : input.sensorType(),
                input.detectionRangeM(),
                input.recognitionRangeM(),
                input.identificationRangeM(),
                input.fovDeg(),
                input.nightEffectiveness(),
                input.foliagePenetration(),
                input.smokeWeatherPenetration(),
                input.detectsFootprints(),
                input.passive(),
                input.requiresLos(),
                sanitizeTags(input.tags()),
                now
        ));

        emitAudit("CATALOG_SENSOR_CREATED", "SENSOR_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toSensorDto(saved);
    }

    @Transactional
    public SensorDefDto updateSensor(UUID id, SensorDefDto input, String ipAddress) {
        SensorDefEntity entity = sensorRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SENSOR_NOT_FOUND", "Sensor definition not found: " + id));

        String code = (input.code() != null && !input.code().isBlank())
                ? requireValidCode(input.code())
                : entity.getCode();
        if (!code.equals(entity.getCode()) && sensorRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Sensor with code already exists: " + code);
        }
        String name = (input.name() != null && !input.name().isBlank())
                ? requireValidName(input.name())
                : entity.getName();
        validateSensorFields(input);

        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(blankToNull(input.description()));
        if (input.sensorType() != null) {
            entity.setSensorType(input.sensorType());
        }
        entity.setDetectionRangeM(input.detectionRangeM());
        entity.setRecognitionRangeM(input.recognitionRangeM());
        entity.setIdentificationRangeM(input.identificationRangeM());
        entity.setFovDeg(input.fovDeg());
        entity.setNightEffectiveness(input.nightEffectiveness());
        entity.setFoliagePenetration(input.foliagePenetration());
        entity.setSmokeWeatherPenetration(input.smokeWeatherPenetration());
        entity.setDetectsFootprints(input.detectsFootprints());
        entity.setPassive(input.passive());
        entity.setRequiresLos(input.requiresLos());
        entity.setTags(sanitizeTags(input.tags()));
        entity.setUpdatedAt(Instant.now());

        SensorDefEntity saved = sensorRepo.save(entity);
        emitAudit("CATALOG_SENSOR_UPDATED", "SENSOR_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toSensorDto(saved);
    }

    @Transactional
    public void deleteSensor(UUID id, String ipAddress) {
        SensorDefEntity entity = sensorRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SENSOR_NOT_FOUND", "Sensor definition not found: " + id));
        sensorRepo.delete(entity);
        emitAudit("CATALOG_SENSOR_DELETED", "SENSOR_DEF", id.toString(),
                Map.of("code", entity.getCode(), "name", entity.getName()), ipAddress);
    }

    // ==================== Comms ====================

    @Transactional(readOnly = true)
    public List<CommsDefDto> listComms(String query) {
        String q = normalize(query);
        return commsRepo.findAllByOrderByCodeAsc().stream()
                .filter(e -> matchesQuery(e.getCode(), e.getName(), e.getDescription(), e.getTags(), q))
                .map(CatalogService::toCommsDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public CommsDefDto getComms(UUID id) {
        return commsRepo.findById(id)
                .map(CatalogService::toCommsDto)
                .orElseThrow(() -> new ResourceNotFoundException("COMMS_NOT_FOUND", "Comms definition not found: " + id));
    }

    @Transactional
    public CommsDefDto createComms(CommsDefDto input, String ipAddress) {
        String code = requireValidCode(input.code());
        if (commsRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Comms with code already exists: " + code);
        }
        String name = requireValidName(input.name());
        validateCommsFields(input);
        Instant now = Instant.now();

        CommsDefEntity saved = commsRepo.save(new CommsDefEntity(
                UUID.randomUUID(),
                code,
                name,
                blankToNull(input.description()),
                capLength(blankOrDefault(input.frequencyBand(), "VHF"), 64),
                input.powerWatts(),
                input.maxRangeKm(),
                input.ewResistance(),
                input.encrypted(),
                input.canRelay(),
                input.uavRelayCapable(),
                sanitizeTags(input.tags()),
                now
        ));

        emitAudit("CATALOG_COMMS_CREATED", "COMMS_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toCommsDto(saved);
    }

    @Transactional
    public CommsDefDto updateComms(UUID id, CommsDefDto input, String ipAddress) {
        CommsDefEntity entity = commsRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("COMMS_NOT_FOUND", "Comms definition not found: " + id));

        String code = (input.code() != null && !input.code().isBlank())
                ? requireValidCode(input.code())
                : entity.getCode();
        if (!code.equals(entity.getCode()) && commsRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Comms with code already exists: " + code);
        }
        String name = (input.name() != null && !input.name().isBlank())
                ? requireValidName(input.name())
                : entity.getName();
        validateCommsFields(input);

        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(blankToNull(input.description()));
        entity.setFrequencyBand(capLength(blankOrDefault(input.frequencyBand(), entity.getFrequencyBand()), 64));
        entity.setPowerWatts(input.powerWatts());
        entity.setMaxRangeKm(input.maxRangeKm());
        entity.setEwResistance(input.ewResistance());
        entity.setEncrypted(input.encrypted());
        entity.setCanRelay(input.canRelay());
        entity.setUavRelayCapable(input.uavRelayCapable());
        entity.setTags(sanitizeTags(input.tags()));
        entity.setUpdatedAt(Instant.now());

        CommsDefEntity saved = commsRepo.save(entity);
        emitAudit("CATALOG_COMMS_UPDATED", "COMMS_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toCommsDto(saved);
    }

    @Transactional
    public void deleteComms(UUID id, String ipAddress) {
        CommsDefEntity entity = commsRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("COMMS_NOT_FOUND", "Comms definition not found: " + id));
        commsRepo.delete(entity);
        emitAudit("CATALOG_COMMS_DELETED", "COMMS_DEF", id.toString(),
                Map.of("code", entity.getCode(), "name", entity.getName()), ipAddress);
    }

    // ==================== EW ====================

    @Transactional(readOnly = true)
    public List<EwDefDto> listEw(EwPattern pattern, String query) {
        String q = normalize(query);
        return ewRepo.findAllByOrderByCodeAsc().stream()
                .filter(e -> pattern == null || e.getPattern() == pattern)
                .filter(e -> matchesQuery(e.getCode(), e.getName(), e.getDescription(), e.getTags(), q))
                .map(CatalogService::toEwDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public EwDefDto getEw(UUID id) {
        return ewRepo.findById(id)
                .map(CatalogService::toEwDto)
                .orElseThrow(() -> new ResourceNotFoundException("EW_NOT_FOUND", "EW definition not found: " + id));
    }

    @Transactional
    public EwDefDto createEw(EwDefDto input, String ipAddress) {
        String code = requireValidCode(input.code());
        if (ewRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "EW system with code already exists: " + code);
        }
        String name = requireValidName(input.name());
        validateEwFields(input);
        Instant now = Instant.now();

        EwDefEntity saved = ewRepo.save(new EwDefEntity(
                UUID.randomUUID(),
                code,
                name,
                blankToNull(input.description()),
                input.pattern() == null ? EwPattern.DOME : input.pattern(),
                input.radiusM(),
                input.sectorAngleDeg(),
                input.jammingPower(),
                input.suppressesUav(),
                input.suppressesFpv(),
                input.suppressesGnss(),
                input.suppressesVhfUhf(),
                sanitizeTags(input.tags()),
                now
        ));

        emitAudit("CATALOG_EW_CREATED", "EW_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toEwDto(saved);
    }

    @Transactional
    public EwDefDto updateEw(UUID id, EwDefDto input, String ipAddress) {
        EwDefEntity entity = ewRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("EW_NOT_FOUND", "EW definition not found: " + id));

        String code = (input.code() != null && !input.code().isBlank())
                ? requireValidCode(input.code())
                : entity.getCode();
        if (!code.equals(entity.getCode()) && ewRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "EW system with code already exists: " + code);
        }
        String name = (input.name() != null && !input.name().isBlank())
                ? requireValidName(input.name())
                : entity.getName();
        validateEwFields(input);

        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(blankToNull(input.description()));
        if (input.pattern() != null) {
            entity.setPattern(input.pattern());
        }
        entity.setRadiusM(input.radiusM());
        entity.setSectorAngleDeg(input.sectorAngleDeg());
        entity.setJammingPower(input.jammingPower());
        entity.setSuppressesUav(input.suppressesUav());
        entity.setSuppressesFpv(input.suppressesFpv());
        entity.setSuppressesGnss(input.suppressesGnss());
        entity.setSuppressesVhfUhf(input.suppressesVhfUhf());
        entity.setTags(sanitizeTags(input.tags()));
        entity.setUpdatedAt(Instant.now());

        EwDefEntity saved = ewRepo.save(entity);
        emitAudit("CATALOG_EW_UPDATED", "EW_DEF", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toEwDto(saved);
    }

    @Transactional
    public void deleteEw(UUID id, String ipAddress) {
        EwDefEntity entity = ewRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("EW_NOT_FOUND", "EW definition not found: " + id));
        ewRepo.delete(entity);
        emitAudit("CATALOG_EW_DELETED", "EW_DEF", id.toString(),
                Map.of("code", entity.getCode(), "name", entity.getName()), ipAddress);
    }

    // ==================== Unit Templates ====================

    @Transactional(readOnly = true)
    public List<UnitTemplateDto> listUnits(UnitCategory category, String query) {
        String q = normalize(query);
        return unitRepo.findAllByOrderByCodeAsc().stream()
                .filter(e -> category == null || e.getCategory() == category)
                .filter(e -> matchesQuery(e.getCode(), e.getName(), e.getDescription(), e.getTags(), q))
                .map(CatalogService::toUnitDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public UnitTemplateDto getUnit(UUID id) {
        return unitRepo.findById(id)
                .map(CatalogService::toUnitDto)
                .orElseThrow(() -> new ResourceNotFoundException("UNIT_TEMPLATE_NOT_FOUND", "Unit template not found: " + id));
    }

    @Transactional
    public UnitTemplateDto createUnit(UnitTemplateDto input, String ipAddress) {
        String code = requireValidCode(input.code());
        if (unitRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Unit template with code already exists: " + code);
        }
        String name = requireValidName(input.name());
        String validSidc = symbologyQueryService.validateSidc(input.sidc20()).code();
        validateAssetLinksStrict(input.defaultAssetId(), input.defaultMaterialId());
        validateUnitFields(input);
        Instant now = Instant.now();

        UnitTemplateEntity saved = unitRepo.save(new UnitTemplateEntity(
                UUID.randomUUID(),
                code,
                name,
                blankToNull(input.description()),
                input.category() == null ? UnitCategory.INFANTRY : input.category(),
                validSidc,
                sanitizeAmplifiers(input.defaultAmplifiers()),
                input.defaultAssetId(),
                input.defaultMaterialId(),
                input.armor(),
                input.mobility(),
                input.equipment(),
                input.capabilities(),
                input.opticalSignature(),
                input.thermalSignature(),
                input.radarCrossSectionM2(),
                sanitizeTags(input.tags()),
                currentUsername(),
                now
        ));

        emitAudit("CATALOG_UNIT_CREATED", "UNIT_TEMPLATE", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName(), "sidc20", saved.getSidc20()), ipAddress);
        return toUnitDto(saved);
    }

    @Transactional
    public UnitTemplateDto updateUnit(UUID id, UnitTemplateDto input, String ipAddress) {
        UnitTemplateEntity entity = unitRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("UNIT_TEMPLATE_NOT_FOUND", "Unit template not found: " + id));

        String code = (input.code() != null && !input.code().isBlank())
                ? requireValidCode(input.code())
                : entity.getCode();
        if (!code.equals(entity.getCode()) && unitRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Unit template with code already exists: " + code);
        }
        String name = (input.name() != null && !input.name().isBlank())
                ? requireValidName(input.name())
                : entity.getName();
        String validSidc = (input.sidc20() != null && !input.sidc20().isBlank())
                ? symbologyQueryService.validateSidc(input.sidc20()).code()
                : entity.getSidc20();
        validateAssetLinksStrict(input.defaultAssetId(), input.defaultMaterialId());
        validateUnitFields(input);

        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(blankToNull(input.description()));
        if (input.category() != null) {
            entity.setCategory(input.category());
        }
        entity.setSidc20(validSidc);
        entity.setDefaultAmplifiers(sanitizeAmplifiers(input.defaultAmplifiers()));
        entity.setDefaultAssetId(input.defaultAssetId());
        entity.setDefaultMaterialId(input.defaultMaterialId());
        entity.setArmor(input.armor());
        entity.setMobility(input.mobility());
        entity.setEquipment(input.equipment());
        entity.setCapabilities(input.capabilities());
        entity.setOpticalSignature(input.opticalSignature());
        entity.setThermalSignature(input.thermalSignature());
        entity.setRadarCrossSectionM2(input.radarCrossSectionM2());
        entity.setTags(sanitizeTags(input.tags()));
        entity.setUpdatedAt(Instant.now());

        UnitTemplateEntity saved = unitRepo.save(entity);
        emitAudit("CATALOG_UNIT_UPDATED", "UNIT_TEMPLATE", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName(), "sidc20", saved.getSidc20()), ipAddress);
        return toUnitDto(saved);
    }

    @Transactional
    public void deleteUnit(UUID id, String ipAddress) {
        UnitTemplateEntity entity = unitRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("UNIT_TEMPLATE_NOT_FOUND", "Unit template not found: " + id));
        unitRepo.delete(entity);
        emitAudit("CATALOG_UNIT_DELETED", "UNIT_TEMPLATE", id.toString(),
                Map.of("code", entity.getCode(), "name", entity.getName()), ipAddress);
    }

    // ==================== Map Object Templates ====================

    @Transactional(readOnly = true)
    public List<MapObjectTemplateDto> listMapObjects(MapObjectCategory category, String query) {
        String q = normalize(query);
        return mapObjectRepo.findAllByOrderByCodeAsc().stream()
                .filter(e -> category == null || e.getCategory() == category)
                .filter(e -> matchesQuery(e.getCode(), e.getName(), e.getDescription(), e.getTags(), q))
                .map(CatalogService::toMapObjectDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public MapObjectTemplateDto getMapObject(UUID id) {
        return mapObjectRepo.findById(id)
                .map(CatalogService::toMapObjectDto)
                .orElseThrow(() -> new ResourceNotFoundException("MAP_OBJECT_NOT_FOUND", "Map object template not found: " + id));
    }

    @Transactional
    public MapObjectTemplateDto createMapObject(MapObjectTemplateDto input, String ipAddress) {
        String code = requireValidCode(input.code());
        if (mapObjectRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Map object template with code already exists: " + code);
        }
        String name = requireValidName(input.name());
        String validSidc = (input.sidc20() != null && !input.sidc20().isBlank())
                ? symbologyQueryService.validateSidc(input.sidc20()).code()
                : null;
        validateAssetLinksStrict(input.defaultAssetId(), input.defaultMaterialId());
        validateMapObjectFields(input);
        Instant now = Instant.now();

        MapObjectTemplateEntity saved = mapObjectRepo.save(new MapObjectTemplateEntity(
                UUID.randomUUID(),
                code,
                name,
                blankToNull(input.description()),
                input.category() == null ? MapObjectCategory.OTHER : input.category(),
                validSidc,
                input.vectorStyle(),
                input.defaultAssetId(),
                input.defaultMaterialId(),
                input.physics(),
                sanitizeTags(input.tags()),
                currentUsername(),
                now
        ));

        emitAudit("CATALOG_MAP_OBJECT_CREATED", "MAP_OBJECT_TEMPLATE", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toMapObjectDto(saved);
    }

    @Transactional
    public MapObjectTemplateDto updateMapObject(UUID id, MapObjectTemplateDto input, String ipAddress) {
        MapObjectTemplateEntity entity = mapObjectRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MAP_OBJECT_NOT_FOUND", "Map object template not found: " + id));

        String code = (input.code() != null && !input.code().isBlank())
                ? requireValidCode(input.code())
                : entity.getCode();
        if (!code.equals(entity.getCode()) && mapObjectRepo.existsByCode(code)) {
            throw new ConflictException("CATALOG_CODE_EXISTS", "Map object template with code already exists: " + code);
        }
        String name = (input.name() != null && !input.name().isBlank())
                ? requireValidName(input.name())
                : entity.getName();
        String validSidc = (input.sidc20() != null && !input.sidc20().isBlank())
                ? symbologyQueryService.validateSidc(input.sidc20()).code()
                : null;
        validateAssetLinksStrict(input.defaultAssetId(), input.defaultMaterialId());
        validateMapObjectFields(input);

        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(blankToNull(input.description()));
        if (input.category() != null) {
            entity.setCategory(input.category());
        }
        entity.setSidc20(validSidc);
        entity.setVectorStyle(input.vectorStyle());
        entity.setDefaultAssetId(input.defaultAssetId());
        entity.setDefaultMaterialId(input.defaultMaterialId());
        entity.setPhysics(input.physics());
        entity.setTags(sanitizeTags(input.tags()));
        entity.setUpdatedAt(Instant.now());

        MapObjectTemplateEntity saved = mapObjectRepo.save(entity);
        emitAudit("CATALOG_MAP_OBJECT_UPDATED", "MAP_OBJECT_TEMPLATE", saved.getId().toString(),
                Map.of("code", saved.getCode(), "name", saved.getName()), ipAddress);
        return toMapObjectDto(saved);
    }

    @Transactional
    public void deleteMapObject(UUID id, String ipAddress) {
        MapObjectTemplateEntity entity = mapObjectRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MAP_OBJECT_NOT_FOUND", "Map object template not found: " + id));
        mapObjectRepo.delete(entity);
        emitAudit("CATALOG_MAP_OBJECT_DELETED", "MAP_OBJECT_TEMPLATE", id.toString(),
                Map.of("code", entity.getCode(), "name", entity.getName()), ipAddress);
    }

    // ==================== Package-Private Upserts for Pack / JSON Import ====================

    AmmoDefEntity upsertAmmoByCode(AmmoDefDto input) {
        String code = requireValidCode(input.code());
        String name = requireValidName(input.name());
        validateAmmoFields(input);
        Instant now = Instant.now();

        return ammoRepo.findByCode(code)
                .map(existing -> {
                    existing.setName(name);
                    existing.setDescription(blankToNull(input.description()));
                    existing.setCaliberMm(input.caliberMm());
                    if (input.ammoType() != null) existing.setAmmoType(input.ammoType());
                    existing.setMuzzleVelocityMs(input.muzzleVelocityMs());
                    existing.setWeightKg(input.weightKg());
                    existing.setPenetrationCurve(sanitizePenetrationCurve(input.penetrationCurve()));
                    existing.setBlastRadiusM(input.blastRadiusM());
                    existing.setFragRadiusM(input.fragRadiusM());
                    existing.setSmokeDurationSec(input.smokeDurationSec());
                    existing.setSmokeRadiusM(input.smokeRadiusM());
                    existing.setDamageHp(input.damageHp());
                    existing.setNonLethal(input.nonLethal());
                    existing.setTags(sanitizeTags(input.tags()));
                    existing.setUpdatedAt(now);
                    return ammoRepo.save(existing);
                })
                .orElseGet(() -> ammoRepo.save(new AmmoDefEntity(
                        resolveNewId(input.id(), ammoRepo::existsById),
                        code,
                        name,
                        blankToNull(input.description()),
                        input.caliberMm(),
                        input.ammoType() == null ? AmmoType.HE : input.ammoType(),
                        input.muzzleVelocityMs(),
                        input.weightKg(),
                        sanitizePenetrationCurve(input.penetrationCurve()),
                        input.blastRadiusM(),
                        input.fragRadiusM(),
                        input.smokeDurationSec(),
                        input.smokeRadiusM(),
                        input.damageHp(),
                        input.nonLethal(),
                        sanitizeTags(input.tags()),
                        now
                )));
    }

    WeaponDefEntity upsertWeaponByCode(WeaponDefDto input, Map<UUID, UUID> ammoIdMap) {
        String code = requireValidCode(input.code());
        String name = requireValidName(input.name());
        validateWeaponFields(input);
        List<UUID> remappedAmmo = sanitizeUuidList(input.compatibleAmmoIds()).stream()
                .map(id -> ammoIdMap.getOrDefault(id, id))
                .distinct()
                .toList();
        Instant now = Instant.now();

        return weaponRepo.findByCode(code)
                .map(existing -> {
                    existing.setName(name);
                    existing.setDescription(blankToNull(input.description()));
                    if (input.category() != null) existing.setCategory(input.category());
                    if (input.guidanceType() != null) existing.setGuidanceType(input.guidanceType());
                    existing.setCompatibleAmmoIds(remappedAmmo);
                    existing.setMinRangeM(input.minRangeM());
                    existing.setEffectiveRangeM(input.effectiveRangeM());
                    existing.setMaxRangeM(input.maxRangeM());
                    existing.setRateOfFireRpm(input.rateOfFireRpm());
                    existing.setBurstSize(Math.max(1, input.burstSize()));
                    existing.setReloadTimeSec(input.reloadTimeSec());
                    existing.setCepM(input.cepM());
                    existing.setStabilized(input.stabilized());
                    existing.setIndirectFire(input.indirectFire());
                    existing.setProjectileFlightSpeedMs(input.projectileFlightSpeedMs());
                    existing.setTags(sanitizeTags(input.tags()));
                    existing.setUpdatedAt(now);
                    return weaponRepo.save(existing);
                })
                .orElseGet(() -> weaponRepo.save(new WeaponDefEntity(
                        resolveNewId(input.id(), weaponRepo::existsById),
                        code,
                        name,
                        blankToNull(input.description()),
                        input.category() == null ? WeaponCategory.SMALL_ARMS : input.category(),
                        input.guidanceType() == null ? GuidanceType.MANUAL : input.guidanceType(),
                        remappedAmmo,
                        input.minRangeM(),
                        input.effectiveRangeM(),
                        input.maxRangeM(),
                        input.rateOfFireRpm(),
                        Math.max(1, input.burstSize()),
                        input.reloadTimeSec(),
                        input.cepM(),
                        input.stabilized(),
                        input.indirectFire(),
                        input.projectileFlightSpeedMs(),
                        sanitizeTags(input.tags()),
                        now
                )));
    }

    SensorDefEntity upsertSensorByCode(SensorDefDto input) {
        String code = requireValidCode(input.code());
        String name = requireValidName(input.name());
        validateSensorFields(input);
        Instant now = Instant.now();

        return sensorRepo.findByCode(code)
                .map(existing -> {
                    existing.setName(name);
                    existing.setDescription(blankToNull(input.description()));
                    if (input.sensorType() != null) existing.setSensorType(input.sensorType());
                    existing.setDetectionRangeM(input.detectionRangeM());
                    existing.setRecognitionRangeM(input.recognitionRangeM());
                    existing.setIdentificationRangeM(input.identificationRangeM());
                    existing.setFovDeg(input.fovDeg());
                    existing.setNightEffectiveness(input.nightEffectiveness());
                    existing.setFoliagePenetration(input.foliagePenetration());
                    existing.setSmokeWeatherPenetration(input.smokeWeatherPenetration());
                    existing.setDetectsFootprints(input.detectsFootprints());
                    existing.setPassive(input.passive());
                    existing.setRequiresLos(input.requiresLos());
                    existing.setTags(sanitizeTags(input.tags()));
                    existing.setUpdatedAt(now);
                    return sensorRepo.save(existing);
                })
                .orElseGet(() -> sensorRepo.save(new SensorDefEntity(
                        resolveNewId(input.id(), sensorRepo::existsById),
                        code,
                        name,
                        blankToNull(input.description()),
                        input.sensorType() == null ? SensorType.OPTICAL : input.sensorType(),
                        input.detectionRangeM(),
                        input.recognitionRangeM(),
                        input.identificationRangeM(),
                        input.fovDeg(),
                        input.nightEffectiveness(),
                        input.foliagePenetration(),
                        input.smokeWeatherPenetration(),
                        input.detectsFootprints(),
                        input.passive(),
                        input.requiresLos(),
                        sanitizeTags(input.tags()),
                        now
                )));
    }

    CommsDefEntity upsertCommsByCode(CommsDefDto input) {
        String code = requireValidCode(input.code());
        String name = requireValidName(input.name());
        validateCommsFields(input);
        Instant now = Instant.now();

        return commsRepo.findByCode(code)
                .map(existing -> {
                    existing.setName(name);
                    existing.setDescription(blankToNull(input.description()));
                    existing.setFrequencyBand(capLength(blankOrDefault(input.frequencyBand(), existing.getFrequencyBand()), 64));
                    existing.setPowerWatts(input.powerWatts());
                    existing.setMaxRangeKm(input.maxRangeKm());
                    existing.setEwResistance(input.ewResistance());
                    existing.setEncrypted(input.encrypted());
                    existing.setCanRelay(input.canRelay());
                    existing.setUavRelayCapable(input.uavRelayCapable());
                    existing.setTags(sanitizeTags(input.tags()));
                    existing.setUpdatedAt(now);
                    return commsRepo.save(existing);
                })
                .orElseGet(() -> commsRepo.save(new CommsDefEntity(
                        resolveNewId(input.id(), commsRepo::existsById),
                        code,
                        name,
                        blankToNull(input.description()),
                        capLength(blankOrDefault(input.frequencyBand(), "VHF"), 64),
                        input.powerWatts(),
                        input.maxRangeKm(),
                        input.ewResistance(),
                        input.encrypted(),
                        input.canRelay(),
                        input.uavRelayCapable(),
                        sanitizeTags(input.tags()),
                        now
                )));
    }

    EwDefEntity upsertEwByCode(EwDefDto input) {
        String code = requireValidCode(input.code());
        String name = requireValidName(input.name());
        validateEwFields(input);
        Instant now = Instant.now();

        return ewRepo.findByCode(code)
                .map(existing -> {
                    existing.setName(name);
                    existing.setDescription(blankToNull(input.description()));
                    if (input.pattern() != null) existing.setPattern(input.pattern());
                    existing.setRadiusM(input.radiusM());
                    existing.setSectorAngleDeg(input.sectorAngleDeg());
                    existing.setJammingPower(input.jammingPower());
                    existing.setSuppressesUav(input.suppressesUav());
                    existing.setSuppressesFpv(input.suppressesFpv());
                    existing.setSuppressesGnss(input.suppressesGnss());
                    existing.setSuppressesVhfUhf(input.suppressesVhfUhf());
                    existing.setTags(sanitizeTags(input.tags()));
                    existing.setUpdatedAt(now);
                    return ewRepo.save(existing);
                })
                .orElseGet(() -> ewRepo.save(new EwDefEntity(
                        resolveNewId(input.id(), ewRepo::existsById),
                        code,
                        name,
                        blankToNull(input.description()),
                        input.pattern() == null ? EwPattern.DOME : input.pattern(),
                        input.radiusM(),
                        input.sectorAngleDeg(),
                        input.jammingPower(),
                        input.suppressesUav(),
                        input.suppressesFpv(),
                        input.suppressesGnss(),
                        input.suppressesVhfUhf(),
                        sanitizeTags(input.tags()),
                        now
                )));
    }

    UnitTemplateEntity upsertUnitByCode(
            UnitTemplateDto input,
            Map<UUID, UUID> weaponIdMap,
            Map<UUID, UUID> ammoIdMap,
            Map<UUID, UUID> sensorIdMap,
            Map<UUID, UUID> commsIdMap,
            Map<UUID, UUID> ewIdMap,
            List<String> warnings
    ) {
        String code = requireValidCode(input.code());
        String name = requireValidName(input.name());
        String validSidc = symbologyQueryService.validateSidc(input.sidc20()).code();
        validateUnitFields(input);

        ResolvedAssetLinks assetLinks = resolveAssetLinksForImport(
                code, input.defaultAssetId(), input.defaultMaterialId(), warnings);
        EquipmentSlots remappedEquipment = remapEquipment(
                input.equipment(), weaponIdMap, ammoIdMap, sensorIdMap, commsIdMap, ewIdMap);
        Instant now = Instant.now();

        return unitRepo.findByCode(code)
                .map(existing -> {
                    existing.setName(name);
                    existing.setDescription(blankToNull(input.description()));
                    if (input.category() != null) existing.setCategory(input.category());
                    existing.setSidc20(validSidc);
                    existing.setDefaultAmplifiers(sanitizeAmplifiers(input.defaultAmplifiers()));
                    existing.setDefaultAssetId(assetLinks.assetId());
                    existing.setDefaultMaterialId(assetLinks.materialId());
                    existing.setArmor(input.armor());
                    existing.setMobility(input.mobility());
                    existing.setEquipment(remappedEquipment);
                    existing.setCapabilities(input.capabilities());
                    existing.setOpticalSignature(input.opticalSignature());
                    existing.setThermalSignature(input.thermalSignature());
                    existing.setRadarCrossSectionM2(input.radarCrossSectionM2());
                    existing.setTags(sanitizeTags(input.tags()));
                    existing.setUpdatedAt(now);
                    return unitRepo.save(existing);
                })
                .orElseGet(() -> unitRepo.save(new UnitTemplateEntity(
                        resolveNewId(input.id(), unitRepo::existsById),
                        code,
                        name,
                        blankToNull(input.description()),
                        input.category() == null ? UnitCategory.INFANTRY : input.category(),
                        validSidc,
                        sanitizeAmplifiers(input.defaultAmplifiers()),
                        assetLinks.assetId(),
                        assetLinks.materialId(),
                        input.armor(),
                        input.mobility(),
                        remappedEquipment,
                        input.capabilities(),
                        input.opticalSignature(),
                        input.thermalSignature(),
                        input.radarCrossSectionM2(),
                        sanitizeTags(input.tags()),
                        currentUsername(),
                        now
                )));
    }

    MapObjectTemplateEntity upsertMapObjectByCode(MapObjectTemplateDto input, List<String> warnings) {
        String code = requireValidCode(input.code());
        String name = requireValidName(input.name());
        String validSidc = (input.sidc20() != null && !input.sidc20().isBlank())
                ? symbologyQueryService.validateSidc(input.sidc20()).code()
                : null;
        validateMapObjectFields(input);

        ResolvedAssetLinks assetLinks = resolveAssetLinksForImport(
                code, input.defaultAssetId(), input.defaultMaterialId(), warnings);
        Instant now = Instant.now();

        return mapObjectRepo.findByCode(code)
                .map(existing -> {
                    existing.setName(name);
                    existing.setDescription(blankToNull(input.description()));
                    if (input.category() != null) existing.setCategory(input.category());
                    existing.setSidc20(validSidc);
                    existing.setVectorStyle(input.vectorStyle());
                    existing.setDefaultAssetId(assetLinks.assetId());
                    existing.setDefaultMaterialId(assetLinks.materialId());
                    existing.setPhysics(input.physics());
                    existing.setTags(sanitizeTags(input.tags()));
                    existing.setUpdatedAt(now);
                    return mapObjectRepo.save(existing);
                })
                .orElseGet(() -> mapObjectRepo.save(new MapObjectTemplateEntity(
                        resolveNewId(input.id(), mapObjectRepo::existsById),
                        code,
                        name,
                        blankToNull(input.description()),
                        input.category() == null ? MapObjectCategory.OTHER : input.category(),
                        validSidc,
                        input.vectorStyle(),
                        assetLinks.assetId(),
                        assetLinks.materialId(),
                        input.physics(),
                        sanitizeTags(input.tags()),
                        currentUsername(),
                        now
                )));
    }

    // ==================== Validation & Helpers ====================

    private void validateAssetLinksStrict(UUID defaultAssetId, UUID defaultMaterialId) {
        if (defaultAssetId != null && assetsQueryService.findModelById(defaultAssetId).isEmpty()) {
            throw new ResourceNotFoundException("MODEL_NOT_FOUND", "Referenced 3D model asset not found: " + defaultAssetId);
        }
        if (defaultMaterialId != null) {
            MaterialPresetDto preset = assetsQueryService.findMaterialPresetById(defaultMaterialId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "PRESET_NOT_FOUND", "Referenced material preset not found: " + defaultMaterialId));
            if (defaultAssetId == null) {
                throw new ValidationException("MATERIAL_REQUIRES_ASSET", "defaultMaterialId requires defaultAssetId");
            }
            if (!defaultAssetId.equals(preset.modelId())) {
                throw new ValidationException("PRESET_MODEL_MISMATCH",
                        "Material preset '" + defaultMaterialId + "' does not belong to model '" + defaultAssetId + "'");
            }
        }
    }

    private ResolvedAssetLinks resolveAssetLinksForImport(
            String code, UUID assetId, UUID materialId, List<String> warnings
    ) {
        UUID resolvedAssetId = assetId;
        UUID resolvedMaterialId = materialId;
        if (resolvedAssetId != null && assetsQueryService.findModelById(resolvedAssetId).isEmpty()) {
            warnings.add("Template '" + code + "': referenced 3D model " + resolvedAssetId + " not found locally; asset link cleared");
            resolvedAssetId = null;
            resolvedMaterialId = null;
        }
        if (resolvedMaterialId != null) {
            Optional<MaterialPresetDto> preset = assetsQueryService.findMaterialPresetById(resolvedMaterialId);
            if (preset.isEmpty() || (resolvedAssetId != null && !resolvedAssetId.equals(preset.get().modelId()))) {
                warnings.add("Template '" + code + "': referenced material preset " + resolvedMaterialId + " not found for model; material link cleared");
                resolvedMaterialId = null;
            }
        }
        return new ResolvedAssetLinks(resolvedAssetId, resolvedMaterialId);
    }

    private static EquipmentSlots remapEquipment(
            EquipmentSlots eq,
            Map<UUID, UUID> weaponIdMap,
            Map<UUID, UUID> ammoIdMap,
            Map<UUID, UUID> sensorIdMap,
            Map<UUID, UUID> commsIdMap,
            Map<UUID, UUID> ewIdMap
    ) {
        if (eq == null) {
            return EquipmentSlots.empty();
        }
        List<WeaponSlotEntry> weapons = eq.weapons().stream()
                .map(w -> new WeaponSlotEntry(
                        w.weaponId() == null ? null : weaponIdMap.getOrDefault(w.weaponId(), w.weaponId()),
                        w.mountLabel(),
                        w.ammoLoadout().stream()
                                .map(a -> new AmmoLoadoutEntry(
                                        a.ammoId() == null ? null : ammoIdMap.getOrDefault(a.ammoId(), a.ammoId()),
                                        Math.max(0, a.count())
                                ))
                                .toList()
                ))
                .toList();
        List<SensorSlotEntry> sensors = eq.sensors().stream()
                .map(s -> new SensorSlotEntry(
                        s.sensorId() == null ? null : sensorIdMap.getOrDefault(s.sensorId(), s.sensorId()),
                        s.mountLabel()
                ))
                .toList();
        List<UUID> commsIds = eq.commsIds().stream()
                .map(id -> commsIdMap.getOrDefault(id, id))
                .distinct()
                .toList();
        List<UUID> ewIds = eq.ewIds().stream()
                .map(id -> ewIdMap.getOrDefault(id, id))
                .distinct()
                .toList();
        return new EquipmentSlots(weapons, sensors, commsIds, ewIds);
    }

    private static void validateAmmoFields(AmmoDefDto dto) {
        requireNonNegative(dto.caliberMm(), "caliberMm");
        requireNonNegative(dto.muzzleVelocityMs(), "muzzleVelocityMs");
        requireNonNegative(dto.weightKg(), "weightKg");
        requireNonNegative(dto.blastRadiusM(), "blastRadiusM");
        requireNonNegative(dto.fragRadiusM(), "fragRadiusM");
        requireNonNegative(dto.smokeDurationSec(), "smokeDurationSec");
        requireNonNegative(dto.smokeRadiusM(), "smokeRadiusM");
        requireNonNegative(dto.damageHp(), "damageHp");
        for (PenetrationPoint p : dto.penetrationCurve()) {
            if (p != null) {
                requireNonNegative(p.distanceM(), "penetrationCurve.distanceM");
                requireNonNegative(p.rhaMm(), "penetrationCurve.rhaMm");
            }
        }
    }

    private static void validateWeaponFields(WeaponDefDto dto) {
        requireNonNegative(dto.minRangeM(), "minRangeM");
        requireNonNegative(dto.effectiveRangeM(), "effectiveRangeM");
        requireNonNegative(dto.maxRangeM(), "maxRangeM");
        if (dto.effectiveRangeM() < dto.minRangeM()) {
            throw new ValidationException("INVALID_RANGE", "effectiveRangeM must be >= minRangeM");
        }
        if (dto.maxRangeM() < dto.effectiveRangeM()) {
            throw new ValidationException("INVALID_RANGE", "maxRangeM must be >= effectiveRangeM");
        }
        requireNonNegative(dto.rateOfFireRpm(), "rateOfFireRpm");
        requireNonNegative(dto.reloadTimeSec(), "reloadTimeSec");
        requireNonNegative(dto.cepM(), "cepM");
        requireNonNegative(dto.projectileFlightSpeedMs(), "projectileFlightSpeedMs");
    }

    private static void validateSensorFields(SensorDefDto dto) {
        requireNonNegative(dto.detectionRangeM(), "detectionRangeM");
        requireNonNegative(dto.recognitionRangeM(), "recognitionRangeM");
        requireNonNegative(dto.identificationRangeM(), "identificationRangeM");
        if (!Double.isFinite(dto.fovDeg()) || dto.fovDeg() <= 0 || dto.fovDeg() > 360.0) {
            throw new ValidationException("INVALID_FOV", "fovDeg must be in (0, 360]");
        }
        requireUnitFactor(dto.nightEffectiveness(), "nightEffectiveness");
        requireUnitFactor(dto.foliagePenetration(), "foliagePenetration");
        requireUnitFactor(dto.smokeWeatherPenetration(), "smokeWeatherPenetration");
    }

    private static void validateCommsFields(CommsDefDto dto) {
        requireNonNegative(dto.powerWatts(), "powerWatts");
        requireNonNegative(dto.maxRangeKm(), "maxRangeKm");
        requireUnitFactor(dto.ewResistance(), "ewResistance");
    }

    private static void validateEwFields(EwDefDto dto) {
        requireNonNegative(dto.radiusM(), "radiusM");
        if (!Double.isFinite(dto.sectorAngleDeg()) || dto.sectorAngleDeg() <= 0 || dto.sectorAngleDeg() > 360.0) {
            throw new ValidationException("INVALID_SECTOR_ANGLE", "sectorAngleDeg must be in (0, 360]");
        }
        requireUnitFactor(dto.jammingPower(), "jammingPower");
    }

    private static void validateUnitFields(UnitTemplateDto dto) {
        requireUnitFactor(dto.opticalSignature(), "opticalSignature");
        requireUnitFactor(dto.thermalSignature(), "thermalSignature");
        requireNonNegative(dto.radarCrossSectionM2(), "radarCrossSectionM2");
        ArmorProfile armor = dto.armor();
        if (!Double.isFinite(armor.maxHp()) || armor.maxHp() <= 0) {
            throw new ValidationException("INVALID_HP", "armor.maxHp must be > 0");
        }
        if (armor.crewCount() < 0) {
            throw new ValidationException("INVALID_CREW", "armor.crewCount must be >= 0");
        }
        MobilityProfile mob = dto.mobility();
        requireNonNegative(mob.maxSpeedRoadKmh(), "mobility.maxSpeedRoadKmh");
        requireNonNegative(mob.maxSpeedOffroadKmh(), "mobility.maxSpeedOffroadKmh");
        requireNonNegative(mob.maxSlopeDeg(), "mobility.maxSlopeDeg");
        requireNonNegative(mob.rangeKm(), "mobility.rangeKm");
        requireNonNegative(mob.enduranceMin(), "mobility.enduranceMin");
        requireNonNegative(mob.maxAltitudeM(), "mobility.maxAltitudeM");
    }

    private static void validateMapObjectFields(MapObjectTemplateDto dto) {
        VectorStyle style = dto.vectorStyle();
        requireUnitFactor(style.opacity(), "vectorStyle.opacity");
        MapObjectPhysics phys = dto.physics();
        requireNonNegative(phys.heightM(), "physics.heightM");
        requireNonNegative(phys.widthM(), "physics.widthM");
        requireNonNegative(phys.lengthM(), "physics.lengthM");
        requireUnitFactor(phys.losOpacity(), "physics.losOpacity");
        requireUnitFactor(phys.coverLevel(), "physics.coverLevel");
        requireNonNegative(phys.protectionRhaMm(), "physics.protectionRhaMm");
        if (!Double.isFinite(phys.maxHp()) || phys.maxHp() <= 0) {
            throw new ValidationException("INVALID_HP", "physics.maxHp must be > 0");
        }
        requireNonNegative(phys.bridgeCapacityTons(), "physics.bridgeCapacityTons");
        if (phys.garrisonCapacity() < 0) {
            throw new ValidationException("INVALID_GARRISON", "physics.garrisonCapacity must be >= 0");
        }
    }

    private static String requireValidCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ValidationException("INVALID_CODE", "Catalog code must not be blank");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 64) {
            throw new ValidationException("INVALID_CODE", "Catalog code must be at most 64 characters");
        }
        return trimmed;
    }

    private static String requireValidName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ValidationException("INVALID_NAME", "Catalog item name must not be blank");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 160) {
            throw new ValidationException("INVALID_NAME", "Catalog item name must be at most 160 characters");
        }
        return trimmed;
    }

    private static void requireNonNegative(double val, String field) {
        if (!Double.isFinite(val) || val < 0.0) {
            throw new ValidationException("INVALID_NUMBER", field + " must be finite and >= 0");
        }
    }

    private static void requireUnitFactor(double val, String field) {
        if (!Double.isFinite(val) || val < 0.0 || val > 1.0) {
            throw new ValidationException("INVALID_FACTOR", field + " must be between 0.0 and 1.0");
        }
    }

    private static List<PenetrationPoint> sanitizePenetrationCurve(List<PenetrationPoint> raw) {
        if (raw == null) return List.of();
        return raw.stream()
                .filter(p -> p != null)
                .sorted(Comparator.comparingDouble(PenetrationPoint::distanceM))
                .toList();
    }

    private static List<UUID> sanitizeUuidList(List<UUID> raw) {
        if (raw == null) return List.of();
        return raw.stream().filter(id -> id != null).distinct().toList();
    }

    private static Map<String, String> sanitizeAmplifiers(Map<String, String> raw) {
        Map<String, String> result = new LinkedHashMap<>();
        if (raw == null) return result;
        raw.forEach((k, v) -> {
            if (k != null && !k.isBlank() && v != null && !v.isBlank()) {
                result.put(k.trim(), v.trim());
            }
        });
        return result;
    }

    private static List<String> sanitizeTags(List<String> raw) {
        if (raw == null) return List.of();
        return raw.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(String::trim)
                .distinct()
                .limit(20)
                .toList();
    }

    private static UUID resolveNewId(UUID requested, java.util.function.Predicate<UUID> existsById) {
        if (requested != null && !existsById.test(requested)) {
            return requested;
        }
        return UUID.randomUUID();
    }

    private static boolean matchesQuery(String code, String name, String description, List<String> tags, String q) {
        if (q.isEmpty()) return true;
        if (normalize(code).contains(q)) return true;
        if (normalize(name).contains(q)) return true;
        if (normalize(description).contains(q)) return true;
        return tags != null && tags.stream().anyMatch(t -> normalize(t).contains(q));
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : capLength(s.trim(), 512);
    }

    private static String blankOrDefault(String s, String fallback) {
        return (s == null || s.isBlank()) ? fallback : s.trim();
    }

    private static String capLength(String value, int maxLen) {
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }

    private String currentUsername() {
        return currentUserProvider.currentUser().map(AuthenticatedUser::username).orElse("system");
    }

    private void emitAudit(String action, String targetType, String targetId, Map<String, Object> details, String ipAddress) {
        eventPublisher.publishEvent(AuditLogRequestedEvent.now(action, targetType, targetId, details, ipAddress));
    }

    // ==================== DTO Mappers ====================

    public static AmmoDefDto toAmmoDto(AmmoDefEntity e) {
        return new AmmoDefDto(
                e.getId(), e.getCode(), e.getName(), e.getDescription(),
                e.getCaliberMm(), e.getAmmoType(), e.getMuzzleVelocityMs(), e.getWeightKg(),
                List.copyOf(e.getPenetrationCurve()),
                e.getBlastRadiusM(), e.getFragRadiusM(), e.getSmokeDurationSec(), e.getSmokeRadiusM(),
                e.getDamageHp(), e.isNonLethal(), List.copyOf(e.getTags()),
                e.getCreatedAt(), e.getUpdatedAt()
        );
    }

    public static WeaponDefDto toWeaponDto(WeaponDefEntity e) {
        return new WeaponDefDto(
                e.getId(), e.getCode(), e.getName(), e.getDescription(),
                e.getCategory(), e.getGuidanceType(), List.copyOf(e.getCompatibleAmmoIds()),
                e.getMinRangeM(), e.getEffectiveRangeM(), e.getMaxRangeM(),
                e.getRateOfFireRpm(), e.getBurstSize(), e.getReloadTimeSec(), e.getCepM(),
                e.isStabilized(), e.isIndirectFire(), e.getProjectileFlightSpeedMs(),
                List.copyOf(e.getTags()), e.getCreatedAt(), e.getUpdatedAt()
        );
    }

    public static SensorDefDto toSensorDto(SensorDefEntity e) {
        return new SensorDefDto(
                e.getId(), e.getCode(), e.getName(), e.getDescription(),
                e.getSensorType(), e.getDetectionRangeM(), e.getRecognitionRangeM(), e.getIdentificationRangeM(),
                e.getFovDeg(), e.getNightEffectiveness(), e.getFoliagePenetration(), e.getSmokeWeatherPenetration(),
                e.isDetectsFootprints(), e.isPassive(), e.isRequiresLos(),
                List.copyOf(e.getTags()), e.getCreatedAt(), e.getUpdatedAt()
        );
    }

    public static CommsDefDto toCommsDto(CommsDefEntity e) {
        return new CommsDefDto(
                e.getId(), e.getCode(), e.getName(), e.getDescription(),
                e.getFrequencyBand(), e.getPowerWatts(), e.getMaxRangeKm(), e.getEwResistance(),
                e.isEncrypted(), e.isCanRelay(), e.isUavRelayCapable(),
                List.copyOf(e.getTags()), e.getCreatedAt(), e.getUpdatedAt()
        );
    }

    public static EwDefDto toEwDto(EwDefEntity e) {
        return new EwDefDto(
                e.getId(), e.getCode(), e.getName(), e.getDescription(),
                e.getPattern(), e.getRadiusM(), e.getSectorAngleDeg(), e.getJammingPower(),
                e.isSuppressesUav(), e.isSuppressesFpv(), e.isSuppressesGnss(), e.isSuppressesVhfUhf(),
                List.copyOf(e.getTags()), e.getCreatedAt(), e.getUpdatedAt()
        );
    }

    public static UnitTemplateDto toUnitDto(UnitTemplateEntity e) {
        return new UnitTemplateDto(
                e.getId(), e.getCode(), e.getName(), e.getDescription(),
                e.getCategory(), e.getSidc20(), Map.copyOf(e.getDefaultAmplifiers()),
                e.getDefaultAssetId(), e.getDefaultMaterialId(),
                e.getArmor(), e.getMobility(), e.getEquipment(), e.getCapabilities(),
                e.getOpticalSignature(), e.getThermalSignature(), e.getRadarCrossSectionM2(),
                List.copyOf(e.getTags()), e.getCreatedBy(), e.getCreatedAt(), e.getUpdatedAt()
        );
    }

    public static MapObjectTemplateDto toMapObjectDto(MapObjectTemplateEntity e) {
        return new MapObjectTemplateDto(
                e.getId(), e.getCode(), e.getName(), e.getDescription(),
                e.getCategory(), e.getSidc20(), e.getVectorStyle(),
                e.getDefaultAssetId(), e.getDefaultMaterialId(),
                e.getPhysics(), List.copyOf(e.getTags()), e.getCreatedBy(), e.getCreatedAt(), e.getUpdatedAt()
        );
    }

    private record ResolvedAssetLinks(UUID assetId, UUID materialId) {
    }
}
