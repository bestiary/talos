package ua.talos.symbology.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SavedSymbolRepository extends JpaRepository<SavedSymbolEntity, UUID> {

    List<SavedSymbolEntity> findAllByOrderBySystemPresetDescUpdatedAtDesc();
}
