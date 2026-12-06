package ua.talos.iam.api;

import java.util.Map;
import java.util.UUID;

/**
 * Public audit logging contract allowing any module to append immutable entries to iam.audit_log.
 */
public interface AuditService {

    void record(
            UUID actorUserId,
            String actorUsername,
            RoleCode actorRole,
            String seatCode,
            String action,
            String targetType,
            String targetId,
            Map<String, Object> details,
            String ipAddress
    );

    void recordForCurrentActor(
            String action,
            String targetType,
            String targetId,
            Map<String, Object> details,
            String ipAddress
    );
}
