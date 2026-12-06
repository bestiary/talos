package ua.talos.iam.internal.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.talos.iam.api.RoleCode;

public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {

    @Query("""
            SELECT a FROM AuditLogEntity a
            WHERE (:actionFilter = '' OR LOWER(a.action) LIKE LOWER(CONCAT('%', :actionFilter, '%')))
              AND (:usernameFilter = '' OR LOWER(a.actorUsername) LIKE LOWER(CONCAT('%', :usernameFilter, '%')))
              AND (:role IS NULL OR a.actorRole = :role)
            ORDER BY a.occurredAt DESC, a.id DESC
            """)
    Page<AuditLogEntity> search(
            @Param("actionFilter") String actionFilter,
            @Param("usernameFilter") String usernameFilter,
            @Param("role") RoleCode role,
            Pageable pageable
    );
}
