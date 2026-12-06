package ua.talos.assets.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ModelAssetRepository extends JpaRepository<ModelAssetEntity, UUID> {

    List<ModelAssetEntity> findAllByOrderByUpdatedAtDesc();

    @Modifying
    @Query("UPDATE ModelAssetEntity m SET m.intactAssetId = NULL WHERE m.intactAssetId = :id")
    void clearIntactReferences(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE ModelAssetEntity m SET m.damagedAssetId = NULL WHERE m.damagedAssetId = :id")
    void clearDamagedReferences(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE ModelAssetEntity m SET m.destroyedAssetId = NULL WHERE m.destroyedAssetId = :id")
    void clearDestroyedReferences(@Param("id") UUID id);
}
