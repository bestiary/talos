package ua.talos.iam.internal.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.iam.api.ActorContext;
import ua.talos.iam.api.AuditService;
import ua.talos.iam.api.IamAuditEvent;
import ua.talos.iam.api.RoleCode;
import ua.talos.iam.internal.persistence.AuditLogEntity;
import ua.talos.iam.internal.persistence.AuditLogRepository;
import ua.talos.iam.internal.security.TalosPrincipal;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuditServiceImpl implements AuditService {

    private final AuditLogRepository auditLogRepository;
    private final ApplicationEventPublisher eventPublisher;

    public AuditServiceImpl(AuditLogRepository auditLogRepository, ApplicationEventPublisher eventPublisher) {
        this.auditLogRepository = auditLogRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public void record(
            UUID actorUserId,
            String actorUsername,
            RoleCode actorRole,
            String seatCode,
            String action,
            String targetType,
            String targetId,
            Map<String, Object> details,
            String ipAddress
    ) {
        Instant now = Instant.now();
        AuditLogEntity entity = new AuditLogEntity(
                now,
                actorUserId,
                actorUsername,
                actorRole,
                seatCode,
                action,
                targetType,
                targetId,
                details,
                ipAddress
        );
        auditLogRepository.save(entity);
        eventPublisher.publishEvent(new IamAuditEvent(now, action, actorUserId, actorUsername, actorRole, seatCode));
    }

    @Override
    @Transactional
    public void recordForCurrentActor(
            String action,
            String targetType,
            String targetId,
            Map<String, Object> details,
            String ipAddress
    ) {
        Optional<ActorContext> actorOpt = extractCurrentActor();
        if (actorOpt.isPresent()) {
            ActorContext actor = actorOpt.get();
            record(
                    actor.userId(),
                    actor.username(),
                    actor.activeRole(),
                    actor.seatCode(),
                    action,
                    targetType,
                    targetId,
                    details,
                    ipAddress
            );
        } else {
            record(null, "system", RoleCode.ADMIN, null, action, targetType, targetId, details, ipAddress);
        }
    }

    static Optional<ActorContext> extractCurrentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof TalosPrincipal principal) {
            return Optional.of(principal.actor());
        }
        return Optional.empty();
    }
}
