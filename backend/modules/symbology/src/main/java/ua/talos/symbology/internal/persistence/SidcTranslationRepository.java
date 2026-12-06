package ua.talos.symbology.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SidcTranslationRepository extends JpaRepository<SidcTranslationEntity, Long> {

    List<SidcTranslationEntity> findAllByOrderByScopeAscSymbolSetAscCodeAsc();

    Optional<SidcTranslationEntity> findByScopeAndSymbolSetAndCode(String scope, String symbolSet, String code);
}
