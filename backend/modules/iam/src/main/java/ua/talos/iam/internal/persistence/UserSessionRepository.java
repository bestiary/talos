package ua.talos.iam.internal.persistence;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSessionEntity, UUID> {

    @EntityGraph(attributePaths = {"user", "seat"})
    Optional<UserSessionEntity> findByTokenHashAndRevokedFalseAndExpiresAtAfter(String tokenHash, Instant now);

    @Query("""
            SELECT s.seat.id, COUNT(s.id)
            FROM UserSessionEntity s
            WHERE s.seat IS NOT NULL
              AND s.revoked = false
              AND s.expiresAt > :now
              AND s.lastSeenAt > :activeCutoff
            GROUP BY s.seat.id
            """)
    List<Object[]> countActiveSessionsPerSeat(@Param("now") Instant now, @Param("activeCutoff") Instant activeCutoff);

    @Query("""
            SELECT COUNT(DISTINCT s.seat.id)
            FROM UserSessionEntity s
            WHERE s.seat IS NOT NULL
              AND s.revoked = false
              AND s.expiresAt > :now
              AND s.lastSeenAt > :activeCutoff
            """)
    long countDistinctActiveSeats(@Param("now") Instant now, @Param("activeCutoff") Instant activeCutoff);

    @Modifying
    @Query("UPDATE UserSessionEntity s SET s.revoked = true WHERE s.seat.id = :seatId AND s.revoked = false")
    int revokeAllBySeatId(@Param("seatId") UUID seatId);

    @Modifying
    @Query("UPDATE UserSessionEntity s SET s.revoked = true WHERE s.user.id = :userId AND s.revoked = false")
    int revokeAllByUserId(@Param("userId") UUID userId);
}
