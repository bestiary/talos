package ua.talos.assets.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface MaterialPresetRepository extends JpaRepository<MaterialPresetEntity, UUID> {

    List<MaterialPresetEntity> findByModelIdOrderByDefaultPresetDescNameAsc(UUID modelId);

    @Modifying
    @Query("UPDATE MaterialPresetEntity p SET p.defaultPreset = FALSE WHERE p.modelId = :modelId AND p.id <> :exceptId")
    void clearDefaultForModelExcept(@Param("modelId") UUID modelId, @Param("exceptId") UUID exceptId);

    void deleteByModelId(UUID modelId);
}
