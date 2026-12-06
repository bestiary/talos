package ua.talos.iam.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import ua.talos.iam.api.RoleCode;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_sessions", schema = "iam")
public class UserSessionEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "token_hash", length = 64, nullable = false, unique = true)
    private String tokenHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seat_id")
    private ClassroomSeatEntity seat;

    @Enumerated(EnumType.STRING)
    @Column(name = "active_role_code", length = 32, nullable = false)
    private RoleCode activeRoleCode;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked", nullable = false)
    private boolean revoked = false;

    protected UserSessionEntity() {
    }

    public UserSessionEntity(
            UUID id,
            String tokenHash,
            UserEntity user,
            ClassroomSeatEntity seat,
            RoleCode activeRoleCode,
            String ipAddress,
            String userAgent,
            Instant now,
            Instant expiresAt
    ) {
        this.id = id;
        this.tokenHash = tokenHash;
        this.user = user;
        this.seat = seat;
        this.activeRoleCode = activeRoleCode;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.createdAt = now;
        this.lastSeenAt = now;
        this.expiresAt = expiresAt;
        this.revoked = false;
    }

    public UUID getId() {
        return id;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public UserEntity getUser() {
        return user;
    }

    public ClassroomSeatEntity getSeat() {
        return seat;
    }

    public RoleCode getActiveRoleCode() {
        return activeRoleCode;
    }

    public void setActiveRoleCode(RoleCode activeRoleCode) {
        this.activeRoleCode = activeRoleCode;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isRevoked() {
        return revoked;
    }

    public void setRevoked(boolean revoked) {
        this.revoked = revoked;
    }
}
