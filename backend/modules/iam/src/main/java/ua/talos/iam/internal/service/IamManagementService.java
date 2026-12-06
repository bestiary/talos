package ua.talos.iam.internal.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.iam.api.ActorContext;
import ua.talos.iam.api.AuditEntryDto;
import ua.talos.iam.api.AuditService;
import ua.talos.iam.api.ClassroomSeatDto;
import ua.talos.iam.api.ClassroomSettingsDto;
import ua.talos.iam.api.RoleCode;
import ua.talos.iam.api.RoleDto;
import ua.talos.iam.api.SeatStatus;
import ua.talos.iam.api.UserSummaryDto;
import ua.talos.iam.internal.persistence.AuditLogEntity;
import ua.talos.iam.internal.persistence.AuditLogRepository;
import ua.talos.iam.internal.persistence.ClassroomSeatEntity;
import ua.talos.iam.internal.persistence.ClassroomSeatRepository;
import ua.talos.iam.internal.persistence.ClassroomSettingsEntity;
import ua.talos.iam.internal.persistence.ClassroomSettingsRepository;
import ua.talos.iam.internal.persistence.RoleRepository;
import ua.talos.iam.internal.persistence.UserEntity;
import ua.talos.iam.internal.persistence.UserRepository;
import ua.talos.iam.internal.persistence.UserSessionRepository;
import ua.talos.shared.api.ConflictException;
import ua.talos.shared.api.ResourceNotFoundException;
import ua.talos.shared.api.ValidationException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class IamManagementService {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final ClassroomSeatRepository seatRepository;
    private final UserSessionRepository sessionRepository;
    private final ClassroomSettingsRepository settingsRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final IamQueryServiceImpl queryService;

    public IamManagementService(
            RoleRepository roleRepository,
            UserRepository userRepository,
            ClassroomSeatRepository seatRepository,
            UserSessionRepository sessionRepository,
            ClassroomSettingsRepository settingsRepository,
            AuditLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            IamQueryServiceImpl queryService
    ) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.seatRepository = seatRepository;
        this.sessionRepository = sessionRepository;
        this.settingsRepository = settingsRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.queryService = queryService;
    }

    @Transactional(readOnly = true)
    public List<RoleDto> listRoles() {
        return roleRepository.findAll().stream()
                .map(r -> new RoleDto(
                        r.getCode(),
                        r.getNameUk(),
                        r.getNameEn(),
                        r.getDescriptionUk(),
                        r.getDescriptionEn(),
                        List.copyOf(r.getPermissions())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UserSummaryDto> listUsers() {
        return userRepository.findAllByOrderByUsernameAsc().stream()
                .map(IamQueryServiceImpl::toUserDto)
                .toList();
    }

    @Transactional
    public UserSummaryDto createUser(
            String username,
            String displayName,
            String rawPassword,
            RoleCode role,
            String ipAddress
    ) {
        String normalizedUsername = username.trim().toLowerCase();
        if (userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new ConflictException("USERNAME_EXISTS", "Username already exists: " + normalizedUsername);
        }

        Instant now = Instant.now();
        UserEntity created = userRepository.save(new UserEntity(
                UUID.randomUUID(),
                normalizedUsername,
                displayName.trim(),
                passwordEncoder.encode(rawPassword),
                role,
                true,
                now
        ));

        auditService.recordForCurrentActor(
                "USER_CREATED",
                "USER",
                created.getId().toString(),
                Map.of("username", created.getUsername(), "role", created.getRoleCode().name()),
                ipAddress
        );
        return IamQueryServiceImpl.toUserDto(created);
    }

    @Transactional
    public UserSummaryDto updateUser(
            UUID userId,
            String displayName,
            RoleCode role,
            Boolean active,
            String newPassword,
            ActorContext actor,
            String ipAddress
    ) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found: " + userId));

        if (active != null && !active && user.getId().equals(actor.userId())) {
            throw new ValidationException("SELF_DISABLE_FORBIDDEN", "Administrator cannot disable own account");
        }

        if (displayName != null && !displayName.isBlank()) {
            user.setDisplayName(displayName.trim());
        }
        if (role != null) {
            user.setRoleCode(role);
        }
        if (active != null) {
            user.setActive(active);
            if (!active) {
                sessionRepository.revokeAllByUserId(user.getId());
            }
        }
        if (newPassword != null && !newPassword.isBlank()) {
            if (newPassword.length() < 6) {
                throw new ValidationException("PASSWORD_TOO_SHORT", "Password must be at least 6 characters");
            }
            user.setPasswordHash(passwordEncoder.encode(newPassword));
        }

        user.setUpdatedAt(Instant.now());
        UserEntity saved = userRepository.save(user);

        auditService.recordForCurrentActor(
                "USER_UPDATED",
                "USER",
                saved.getId().toString(),
                Map.of("username", saved.getUsername(), "role", saved.getRoleCode().name(), "active", saved.isActive()),
                ipAddress
        );
        return IamQueryServiceImpl.toUserDto(saved);
    }

    @Transactional(readOnly = true)
    public List<ClassroomSeatDto> listSeats() {
        Instant now = Instant.now();
        Map<UUID, Long> activeCounts = queryService.loadActiveSeatCounts(now);
        return seatRepository.findAllByOrderBySeatNumberAsc().stream()
                .map(seat -> IamQueryServiceImpl.toSeatDto(seat, activeCounts.getOrDefault(seat.getId(), 0L)))
                .toList();
    }

    @Transactional
    public ClassroomSeatDto updateSeat(
            UUID seatId,
            String label,
            RoleCode defaultRole,
            UUID assignedUserId,
            boolean clearAssignedUser,
            String assignedOobNodeRef,
            Boolean quickLoginEnabled,
            Boolean locked,
            String ipAddress
    ) {
        ClassroomSeatEntity seat = seatRepository.findWithUserById(seatId)
                .orElseThrow(() -> new ResourceNotFoundException("SEAT_NOT_FOUND", "Seat not found: " + seatId));

        if (label != null && !label.isBlank()) {
            seat.setLabel(label.trim());
        }
        if (defaultRole != null) {
            seat.setDefaultRoleCode(defaultRole);
        }
        if (clearAssignedUser) {
            seat.setAssignedUser(null);
        } else if (assignedUserId != null) {
            UserEntity user = userRepository.findById(assignedUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Assigned user not found: " + assignedUserId));
            seat.setAssignedUser(user);
        }
        if (assignedOobNodeRef != null) {
            seat.setAssignedOobNodeRef(assignedOobNodeRef.isBlank() ? null : assignedOobNodeRef.trim());
        }
        if (quickLoginEnabled != null) {
            seat.setQuickLoginEnabled(quickLoginEnabled);
        }
        if (locked != null) {
            if (locked) {
                seat.setStatus(SeatStatus.LOCKED);
                sessionRepository.revokeAllBySeatId(seat.getId());
            } else if (seat.getStatus() == SeatStatus.LOCKED) {
                seat.setStatus(SeatStatus.OFFLINE);
            }
        }
        seat.setUpdatedAt(Instant.now());
        ClassroomSeatEntity saved = seatRepository.save(seat);

        auditService.recordForCurrentActor(
                "SEAT_UPDATED",
                "CLASSROOM_SEAT",
                saved.getSeatCode(),
                Map.of("role", saved.getDefaultRoleCode().name(), "status", saved.getStatus().name()),
                ipAddress
        );

        Map<UUID, Long> counts = queryService.loadActiveSeatCounts(Instant.now());
        return IamQueryServiceImpl.toSeatDto(saved, counts.getOrDefault(saved.getId(), 0L));
    }

    @Transactional
    public int kickSeatSessions(UUID seatId, String ipAddress) {
        ClassroomSeatEntity seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new ResourceNotFoundException("SEAT_NOT_FOUND", "Seat not found: " + seatId));

        int revoked = sessionRepository.revokeAllBySeatId(seat.getId());
        if (seat.getStatus() == SeatStatus.ONLINE) {
            seat.setStatus(SeatStatus.OFFLINE);
            seat.setUpdatedAt(Instant.now());
            seatRepository.save(seat);
        }

        auditService.recordForCurrentActor(
                "SEAT_SESSIONS_REVOKED",
                "CLASSROOM_SEAT",
                seat.getSeatCode(),
                Map.of("revokedSessions", revoked),
                ipAddress
        );
        return revoked;
    }

    @Transactional(readOnly = true)
    public ClassroomSettingsDto getSettings() {
        ClassroomSettingsEntity settings = settingsRepository.findById((short) 1)
                .orElseThrow(() -> new ResourceNotFoundException("SETTINGS_MISSING", "Classroom settings not initialized"));
        return new ClassroomSettingsDto(
                settings.getClassroomName(),
                settings.isQuickSeatLoginEnabled(),
                settings.getMaxSeats(),
                settings.getUpdatedAt()
        );
    }

    @Transactional
    public ClassroomSettingsDto updateSettings(
            String classroomName,
            Boolean quickSeatLoginEnabled,
            Integer maxSeats,
            String ipAddress
    ) {
        ClassroomSettingsEntity settings = settingsRepository.findById((short) 1)
                .orElseThrow(() -> new ResourceNotFoundException("SETTINGS_MISSING", "Classroom settings not initialized"));

        if (classroomName != null && !classroomName.isBlank()) {
            settings.setClassroomName(classroomName.trim());
        }
        if (quickSeatLoginEnabled != null) {
            settings.setQuickSeatLoginEnabled(quickSeatLoginEnabled);
        }
        if (maxSeats != null && maxSeats >= 1 && maxSeats <= 100) {
            settings.setMaxSeats(maxSeats);
        }
        settings.setUpdatedAt(Instant.now());
        ClassroomSettingsEntity saved = settingsRepository.save(settings);

        auditService.recordForCurrentActor(
                "CLASSROOM_SETTINGS_UPDATED",
                "CLASSROOM_SETTINGS",
                "1",
                Map.of("quickSeatLoginEnabled", saved.isQuickSeatLoginEnabled(), "classroomName", saved.getClassroomName()),
                ipAddress
        );

        return new ClassroomSettingsDto(
                saved.getClassroomName(),
                saved.isQuickSeatLoginEnabled(),
                saved.getMaxSeats(),
                saved.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public AuditPageView searchAudit(String action, String username, RoleCode role, int page, int size) {
        int clampedPage = Math.max(page, 0);
        int clampedSize = Math.min(Math.max(size, 1), 100);
        String actionFilter = action == null ? "" : action.trim();
        String usernameFilter = username == null ? "" : username.trim();

        Page<AuditLogEntity> result = auditLogRepository.search(
                actionFilter,
                usernameFilter,
                role,
                PageRequest.of(clampedPage, clampedSize)
        );

        List<AuditEntryDto> items = result.getContent().stream()
                .map(a -> new AuditEntryDto(
                        a.getId(),
                        a.getOccurredAt(),
                        a.getActorUserId(),
                        a.getActorUsername(),
                        a.getActorRole(),
                        a.getSeatCode(),
                        a.getAction(),
                        a.getTargetType(),
                        a.getTargetId(),
                        a.getDetails(),
                        a.getIpAddress()
                ))
                .toList();

        return new AuditPageView(items, result.getTotalElements(), result.getTotalPages(), clampedPage, clampedSize);
    }

    public record AuditPageView(
            List<AuditEntryDto> items,
            long totalElements,
            int totalPages,
            int page,
            int size
    ) {
    }
}
