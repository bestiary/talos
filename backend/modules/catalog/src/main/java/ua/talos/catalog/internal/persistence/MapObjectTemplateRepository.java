package ua.talos.catalog.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MapObjectTemplateRepository extends JpaRepository<MapObjectTemplateEntity, UUID> {

    Optional<MapObjectTemplateEntity> findByCode(String code);

    boolean existsByCode(String code);

    List<MapObjectTemplateEntity> findAllByOrderByCodeAsc();
}
