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
import ua.talos.iam.api.SeatStatus;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "classroom_seats", schema = "iam")
public class ClassroomSeatEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "seat_number", nullable = false, unique = true)
    private int seatNumber;

    @Column(name = "seat_code", length = 32, nullable = false, unique = true)
    private String seatCode;

    @Column(name = "label", length = 128, nullable = false)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_role_code", length = 32, nullable = false)
    private RoleCode defaultRoleCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_user_id")
    private UserEntity assignedUser;

    @Column(name = "assigned_oob_node_ref", length = 128)
    private String assignedOobNodeRef;

    @Column(name = "quick_login_enabled", nullable = false)
    private boolean quickLoginEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false)
    private SeatStatus status = SeatStatus.OFFLINE;

    @Column(name = "last_ip", length = 64)
    private String lastIp;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ClassroomSeatEntity() {
    }

    public UUID getId() {
        return id;
    }

    public int getSeatNumber() {
        return seatNumber;
    }

    public String getSeatCode() {
        return seatCode;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public RoleCode getDefaultRoleCode() {
        return defaultRoleCode;
    }

    public void setDefaultRoleCode(RoleCode defaultRoleCode) {
        this.defaultRoleCode = defaultRoleCode;
    }

    public UserEntity getAssignedUser() {
        return assignedUser;
    }

    public void setAssignedUser(UserEntity assignedUser) {
        this.assignedUser = assignedUser;
    }

    public String getAssignedOobNodeRef() {
        return assignedOobNodeRef;
    }

    public void setAssignedOobNodeRef(String assignedOobNodeRef) {
        this.assignedOobNodeRef = assignedOobNodeRef;
    }

    public boolean isQuickLoginEnabled() {
        return quickLoginEnabled;
    }

    public void setQuickLoginEnabled(boolean quickLoginEnabled) {
        this.quickLoginEnabled = quickLoginEnabled;
    }

    public SeatStatus getStatus() {
        return status;
    }

    public void setStatus(SeatStatus status) {
        this.status = status;
    }

    public String getLastIp() {
        return lastIp;
    }

    public void setLastIp(String lastIp) {
        this.lastIp = lastIp;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
