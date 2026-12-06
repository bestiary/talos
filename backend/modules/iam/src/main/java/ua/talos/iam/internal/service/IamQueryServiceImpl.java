package ua.talos.iam.internal.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.iam.api.ActorContext;
import ua.talos.iam.api.ClassroomSeatDto;
import ua.talos.iam.api.IamQueryService;
import ua.talos.iam.api.SeatStatus;
import ua.talos.iam.api.UserSummaryDto;
import ua.talos.iam.internal.persistence.ClassroomSeatEntity;
import ua.talos.iam.internal.persistence.ClassroomSeatRepository;
import ua.talos.iam.internal.persistence.UserEntity;
import ua.talos.iam.internal.persistence.UserRepository;
import ua.talos.iam.internal.persistence.UserSessionRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class IamQueryServiceImpl implements IamQueryService {

    static final Duration ACTIVE_SEAT_WINDOW = Duration.ofMinutes(5);

    private final UserRepository userRepository;
    private final ClassroomSeatRepository seatRepository;
    private final UserSessionRepository sessionRepository;

    public IamQueryServiceImpl(
            UserRepository userRepository,
            ClassroomSeatRepository seatRepository,
            UserSessionRepository sessionRepository
    ) {
        this.userRepository = userRepository;
        this.seatRepository = seatRepository;
        this.sessionRepository = sessionRepository;
    }

    @Override
    public Optional<ActorContext> currentActor() {
        return AuditServiceImpl.extractCurrentActor();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummaryDto> findUserById(UUID userId) {
        return userRepository.findById(userId).map(IamQueryServiceImpl::toUserDto);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ClassroomSeatDto> findSeatByCode(String seatCode) {
        Instant now = Instant.now();
        Map<UUID, Long> activeCounts = loadActiveSeatCounts(now);
        return seatRepository.findBySeatCodeIgnoreCase(seatCode)
                .map(seat -> toSeatDto(seat, activeCounts.getOrDefault(seat.getId(), 0L)));
    }

    @Override
    @Transactional(readOnly = true)
    public long countActiveSeats() {
        Instant now = Instant.now();
        return sessionRepository.countDistinctActiveSeats(now, now.minus(ACTIVE_SEAT_WINDOW));
    }

    @Override
    @Transactional(readOnly = true)
    public long countTotalSeats() {
        return seatRepository.count();
    }

    Map<UUID, Long> loadActiveSeatCounts(Instant now) {
        List<Object[]> rows = sessionRepository.countActiveSessionsPerSeat(now, now.minus(ACTIVE_SEAT_WINDOW));
        Map<UUID, Long> map = new HashMap<>(rows.size());
        for (Object[] row : rows) {
            map.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return map;
    }

    static UserSummaryDto toUserDto(UserEntity entity) {
        return new UserSummaryDto(
                entity.getId(),
                entity.getUsername(),
                entity.getDisplayName(),
                entity.getRoleCode(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    static ClassroomSeatDto toSeatDto(ClassroomSeatEntity seat, long activeSessionCount) {
        SeatStatus effectiveStatus = seat.getStatus() == SeatStatus.LOCKED
                ? SeatStatus.LOCKED
                : (activeSessionCount > 0 ? SeatStatus.ONLINE : SeatStatus.OFFLINE);

        UserEntity assigned = seat.getAssignedUser();
        return new ClassroomSeatDto(
                seat.getId(),
                seat.getSeatNumber(),
                seat.getSeatCode(),
                seat.getLabel(),
                seat.getDefaultRoleCode(),
                assigned != null ? assigned.getId() : null,
                assigned != null ? assigned.getUsername() : null,
                assigned != null ? assigned.getDisplayName() : null,
                seat.getAssignedOobNodeRef(),
                seat.isQuickLoginEnabled(),
                effectiveStatus,
                seat.getLastIp(),
                seat.getLastSeenAt(),
                activeSessionCount
        );
    }
}
