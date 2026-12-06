package ua.talos.catalog.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UnitTemplateRepository extends JpaRepository<UnitTemplateEntity, UUID> {

    Optional<UnitTemplateEntity> findByCode(String code);

    boolean existsByCode(String code);

    List<UnitTemplateEntity> findAllByOrderByCodeAsc();
}
