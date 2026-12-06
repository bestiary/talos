package ua.talos.iam.internal.service;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import ua.talos.iam.api.AuditService;
import ua.talos.shared.api.AuditLogRequestedEvent;
import ua.talos.shared.api.AuthenticatedUser;
import ua.talos.shared.api.CurrentUserProvider;

import java.util.Optional;

/**
 * Bridges shared-kernel ports (CurrentUserProvider & AuditLogRequestedEvent) to IAM internals.
 */
@Component
public class IamSharedPortAdapter implements CurrentUserProvider {

    private final AuditService auditService;

    public IamSharedPortAdapter(AuditService auditService) {
        this.auditService = auditService;
    }

    @Override
    public Optional<AuthenticatedUser> currentUser() {
        return AuditServiceImpl.extractCurrentActor()
                .map(actor -> new AuthenticatedUser(
                        actor.userId(),
                        actor.username(),
                        actor.activeRole().name(),
                        actor.seatCode()
                ));
    }

    @EventListener
    public void onAuditRequested(AuditLogRequestedEvent event) {
        auditService.recordForCurrentActor(
                event.action(),
                event.targetType(),
                event.targetId(),
                event.details(),
                event.ipAddress()
        );
    }
}
