package ua.talos.iam.internal.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.iam.api.ActorContext;
import ua.talos.iam.api.AuditService;
import ua.talos.iam.api.ClassroomSeatDto;
import ua.talos.iam.api.RoleCode;
import ua.talos.iam.api.SeatStatus;
import ua.talos.iam.internal.persistence.ClassroomSeatEntity;
import ua.talos.iam.internal.persistence.ClassroomSeatRepository;
import ua.talos.iam.internal.persistence.ClassroomSettingsEntity;
import ua.talos.iam.internal.persistence.ClassroomSettingsRepository;
import ua.talos.iam.internal.persistence.UserEntity;
import ua.talos.iam.internal.persistence.UserRepository;
import ua.talos.iam.internal.persistence.UserSessionEntity;
import ua.talos.iam.internal.persistence.UserSessionRepository;
import ua.talos.iam.internal.security.TokenHasher;
import ua.talos.shared.api.ForbiddenException;
import ua.talos.shared.api.ResourceNotFoundException;
import ua.talos.shared.api.UnauthorizedException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class IamAuthService {

    private static final Duration SESSION_TTL = Duration.ofHours(12);

    private final UserRepository userRepository;
    private final ClassroomSeatRepository seatRepository;
    private final UserSessionRepository sessionRepository;
    private final ClassroomSettingsRepository settingsRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenHasher tokenHasher;
    private final AuditService auditService;
    private final IamQueryServiceImpl queryService;

    public IamAuthService(
            UserRepository userRepository,
            ClassroomSeatRepository seatRepository,
            UserSessionRepository sessionRepository,
            ClassroomSettingsRepository settingsRepository,
            PasswordEncoder passwordEncoder,
            TokenHasher tokenHasher,
            AuditService auditService,
            IamQueryServiceImpl queryService
    ) {
        this.userRepository = userRepository;
        this.seatRepository = seatRepository;
        this.sessionRepository = sessionRepository;
        this.settingsRepository = settingsRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenHasher = tokenHasher;
        this.auditService = auditService;
        this.queryService = queryService;
    }

    @Transactional(readOnly = true)
    public AuthConfigView getAuthConfig() {
        ClassroomSettingsEntity settings = loadSettings();
        Instant now = Instant.now();
        Map<UUID, Long> activeCounts = queryService.loadActiveSeatCounts(now);

        List<QuickSeatOption> seats = settings.isQuickSeatLoginEnabled()
                ? seatRepository.findAllByOrderBySeatNumberAsc().stream()
                .filter(seat -> seat.isQuickLoginEnabled() && seat.getStatus() != SeatStatus.LOCKED)
                .map(seat -> {
                    ClassroomSeatDto dto = IamQueryServiceImpl.toSeatDto(seat, activeCounts.getOrDefault(seat.getId(), 0L));
                    return new QuickSeatOption(
                            dto.seatCode(),
                            dto.seatNumber(),
                            dto.label(),
                            dto.defaultRole(),
                            dto.status()
                    );
                })
                .toList()
                : List.of();

        return new AuthConfigView(settings.getClassroomName(), settings.isQuickSeatLoginEnabled(), seats);
    }

    @Transactional
    public AuthSessionResult loginWithPassword(
            String username,
            String password,
            String seatCode,
            String ipAddress,
            String userAgent
    ) {
        UserEntity user = userRepository.findByUsernameIgnoreCase(username.trim())
                .orElseThrow(() -> {
                    auditService.record(
                            null, username.trim(), RoleCode.OBSERVER, seatCode,
                            "AUTH_LOGIN_FAILED", "USER", username.trim(),
                            Map.of("reason", "unknown_user"), ipAddress
                    );
                    return new UnauthorizedException("INVALID_CREDENTIALS", "Invalid username or password");
                });

        if (!user.isActive()) {
            auditService.record(
                    user.getId(), user.getUsername(), user.getRoleCode(), seatCode,
                    "AUTH_LOGIN_FAILED", "USER", user.getId().toString(),
                    Map.of("reason", "user_disabled"), ipAddress
            );
            throw new ForbiddenException("USER_DISABLED", "User account is disabled");
        }

        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            auditService.record(
                    user.getId(), user.getUsername(), user.getRoleCode(), seatCode,
                    "AUTH_LOGIN_FAILED", "USER", user.getId().toString(),
                    Map.of("reason", "bad_password"), ipAddress
            );
            throw new UnauthorizedException("INVALID_CREDENTIALS", "Invalid username or password");
        }

        ClassroomSeatEntity seat = null;
        if (seatCode != null && !seatCode.isBlank()) {
            seat = seatRepository.findBySeatCodeIgnoreCase(seatCode.trim())
                    .orElseThrow(() -> new ResourceNotFoundException("SEAT_NOT_FOUND", "Classroom seat not found: " + seatCode));
            if (seat.getStatus() == SeatStatus.LOCKED) {
                throw new ForbiddenException("SEAT_LOCKED", "Selected classroom seat is locked");
            }
        }

        return issueSession(user, seat, user.getRoleCode(), "AUTH_LOGIN", ipAddress, userAgent);
    }

    @Transactional
    public AuthSessionResult loginQuickSeat(String seatCode, String ipAddress, String userAgent) {
        ClassroomSettingsEntity settings = loadSettings();
        if (!settings.isQuickSeatLoginEnabled()) {
            throw new ForbiddenException("QUICK_SEAT_DISABLED", "Quick classroom seat login is disabled by administrator");
        }

        ClassroomSeatEntity seat = seatRepository.findBySeatCodeIgnoreCase(seatCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("SEAT_NOT_FOUND", "Classroom seat not found: " + seatCode));

        if (seat.getStatus() == SeatStatus.LOCKED) {
            throw new ForbiddenException("SEAT_LOCKED", "Classroom seat is locked: " + seat.getSeatCode());
        }
        if (!seat.isQuickLoginEnabled()) {
            throw new ForbiddenException("SEAT_QUICK_LOGIN_DISABLED", "Quick login is disabled for seat: " + seat.getSeatCode());
        }

        UserEntity user = seat.getAssignedUser();
        if (user == null || !user.isActive()) {
            user = userRepository.findAllByOrderByUsernameAsc().stream()
                    .filter(u -> u.isActive() && u.getRoleCode() == seat.getDefaultRoleCode())
                    .findFirst()
                    .orElseThrow(() -> new ForbiddenException("NO_ACTIVE_SEAT_USER", "No active account bound to seat " + seat.getSeatCode()));
        }

        return issueSession(user, seat, seat.getDefaultRoleCode(), "AUTH_QUICK_SEAT_LOGIN", ipAddress, userAgent);
    }

    @Transactional
    public void logout(ActorContext actor, String ipAddress) {
        UserSessionEntity session = sessionRepository.findById(actor.sessionId())
                .orElse(null);
        if (session != null && !session.isRevoked()) {
            session.setRevoked(true);
            sessionRepository.save(session);
        }
        auditService.record(
                actor.userId(),
                actor.username(),
                actor.activeRole(),
                actor.seatCode(),
                "AUTH_LOGOUT",
                "SESSION",
                actor.sessionId().toString(),
                Map.of(),
                ipAddress
        );
    }

    @Transactional
    public HeartbeatResult heartbeat(ActorContext actor, String ipAddress) {
        Instant now = Instant.now();
        sessionRepository.findById(actor.sessionId()).ifPresent(session -> {
            session.setLastSeenAt(now);
            sessionRepository.save(session);
            ClassroomSeatEntity seat = session.getSeat();
            if (seat != null && seat.getStatus() != SeatStatus.LOCKED) {
                seat.setStatus(SeatStatus.ONLINE);
                seat.setLastSeenAt(now);
                seat.setLastIp(ipAddress);
                seat.setUpdatedAt(now);
                seatRepository.save(seat);
            }
        });
        return new HeartbeatResult(now, queryService.countActiveSeats(), queryService.countTotalSeats());
    }

    @Transactional
    public ActorContext switchPreviewRole(ActorContext actor, RoleCode targetRole, String ipAddress) {
        if (!actor.baseRole().canSwitchPreviewRole()) {
            throw new ForbiddenException("ROLE_SWITCH_FORBIDDEN", "Only ADMIN and EXCON can switch preview role");
        }
        if (actor.baseRole() == RoleCode.EXCON && targetRole == RoleCode.ADMIN) {
            throw new ForbiddenException("ROLE_ESCALATION_FORBIDDEN", "EXCON cannot elevate session to ADMIN");
        }

        UserSessionEntity session = sessionRepository.findById(actor.sessionId())
                .orElseThrow(() -> new UnauthorizedException("SESSION_NOT_FOUND", "Session no longer valid"));
        session.setActiveRoleCode(targetRole);
        session.setLastSeenAt(Instant.now());
        sessionRepository.save(session);

        auditService.record(
                actor.userId(),
                actor.username(),
                actor.activeRole(),
                actor.seatCode(),
                "AUTH_SWITCH_ROLE",
                "SESSION",
                actor.sessionId().toString(),
                Map.of("from", actor.activeRole().name(), "to", targetRole.name()),
                ipAddress
        );

        return new ActorContext(
                actor.userId(),
                actor.username(),
                actor.displayName(),
                actor.baseRole(),
                targetRole,
                actor.seatId(),
                actor.seatCode(),
                actor.seatLabel(),
                actor.sessionId(),
                targetRole.defaultPermissions()
        );
    }

    private AuthSessionResult issueSession(
            UserEntity user,
            ClassroomSeatEntity seat,
            RoleCode activeRole,
            String auditAction,
            String ipAddress,
            String userAgent
    ) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(SESSION_TTL);
        String rawToken = tokenHasher.generateRawToken();
        String tokenHash = tokenHasher.sha256Hex(rawToken);
        UUID sessionId = UUID.randomUUID();

        UserSessionEntity session = new UserSessionEntity(
                sessionId,
                tokenHash,
                user,
                seat,
                activeRole,
                ipAddress,
                truncate(userAgent, 250),
                now,
                expiresAt
        );
        sessionRepository.save(session);

        if (seat != null) {
            seat.setStatus(SeatStatus.ONLINE);
            seat.setLastIp(ipAddress);
            seat.setLastSeenAt(now);
            seat.setUpdatedAt(now);
            seatRepository.save(seat);
        }

        auditService.record(
                user.getId(),
                user.getUsername(),
                activeRole,
                seat != null ? seat.getSeatCode() : null,
                auditAction,
                "SESSION",
                sessionId.toString(),
                Map.of("seatCode", seat != null ? seat.getSeatCode() : "NONE"),
                ipAddress
        );

        ActorContext actor = new ActorContext(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getRoleCode(),
                activeRole,
                seat != null ? seat.getId() : null,
                seat != null ? seat.getSeatCode() : null,
                seat != null ? seat.getLabel() : null,
                sessionId,
                activeRole.defaultPermissions()
        );

        return new AuthSessionResult(rawToken, expiresAt, actor);
    }

    private ClassroomSettingsEntity loadSettings() {
        return settingsRepository.findById((short) 1)
                .orElseThrow(() -> new ResourceNotFoundException("SETTINGS_MISSING", "Classroom settings not initialized"));
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    public record QuickSeatOption(
            String seatCode,
            int seatNumber,
            String label,
            RoleCode defaultRole,
            SeatStatus status
    ) {
    }

    public record AuthConfigView(
            String classroomName,
            boolean quickSeatLoginEnabled,
            List<QuickSeatOption> quickSeats
    ) {
    }

    public record AuthSessionResult(
            String token,
            Instant expiresAt,
            ActorContext actor
    ) {
    }

    public record HeartbeatResult(
            Instant serverTime,
            long activeSeats,
            long totalSeats
    ) {
    }
}
