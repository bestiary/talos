package ua.talos.catalog.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WeaponDefRepository extends JpaRepository<WeaponDefEntity, UUID> {

    Optional<WeaponDefEntity> findByCode(String code);

    boolean existsByCode(String code);

    List<WeaponDefEntity> findAllByOrderByCodeAsc();
}
