package ua.talos.catalog.internal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.assets.api.AssetsQueryService;
import ua.talos.assets.api.MaterialPresetDto;
import ua.talos.assets.api.ModelAssetDto;
import ua.talos.catalog.internal.persistence.UnitTemplateEntity;
import ua.talos.catalog.internal.persistence.UnitTemplateRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Idempotently links starter 3D .glb models and default camo presets from the assets module
 * onto starter unit templates (UNIT-MBT-T64BV, UNIT-UAV-RECON, UNIT-UAV-FPV) when unlinked.
 */
@Component
@Order(200)
public class CatalogStarterAssetLinker implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogStarterAssetLinker.class);

    private final AssetsQueryService assetsQueryService;
    private final UnitTemplateRepository unitRepo;

    public CatalogStarterAssetLinker(AssetsQueryService assetsQueryService, UnitTemplateRepository unitRepo) {
        this.assetsQueryService = assetsQueryService;
        this.unitRepo = unitRepo;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<ModelAssetDto> models = assetsQueryService.listAllModels();
        if (models.isEmpty()) {
            return;
        }

        Optional<ModelAssetDto> starterTank = models.stream()
                .filter(m -> m.name() != null && (m.name().contains("Танк") || m.name().contains("ОБТ")))
                .findFirst();
        Optional<ModelAssetDto> starterUav = models.stream()
                .filter(m -> m.name() != null && (m.name().contains("Квадрокоптер") || m.name().contains("БПЛА")))
                .findFirst();

        int linkedCount = 0;
        if (starterTank.isPresent()) {
            UUID modelId = starterTank.get().id();
            UUID presetId = resolveDefaultPresetId(modelId);
            if (linkIfUnassigned("UNIT-MBT-T64BV", modelId, presetId)) {
                linkedCount++;
            }
        }
        if (starterUav.isPresent()) {
            UUID modelId = starterUav.get().id();
            UUID presetId = resolveDefaultPresetId(modelId);
            for (String uavCode : List.of("UNIT-UAV-RECON", "UNIT-UAV-FPV")) {
                if (linkIfUnassigned(uavCode, modelId, presetId)) {
                    linkedCount++;
                }
            }
        }

        if (linkedCount > 0) {
            log.info("TALOS catalog starter linker attached 3D starter assets to {} unit template(s)", linkedCount);
        }
    }

    private UUID resolveDefaultPresetId(UUID modelId) {
        List<MaterialPresetDto> presets = assetsQueryService.listPresetsForModel(modelId);
        return presets.stream()
                .filter(MaterialPresetDto::isDefault)
                .findFirst()
                .or(() -> presets.stream().findFirst())
                .map(MaterialPresetDto::id)
                .orElse(null);
    }

    private boolean linkIfUnassigned(String unitCode, UUID modelId, UUID presetId) {
        Optional<UnitTemplateEntity> opt = unitRepo.findByCode(unitCode);
        if (opt.isEmpty()) {
            return false;
        }
        UnitTemplateEntity entity = opt.get();
        if (entity.getDefaultAssetId() != null) {
            return false;
        }
        entity.setDefaultAssetId(modelId);
        entity.setDefaultMaterialId(presetId);
        entity.setUpdatedAt(Instant.now());
        unitRepo.save(entity);
        return true;
    }
}
