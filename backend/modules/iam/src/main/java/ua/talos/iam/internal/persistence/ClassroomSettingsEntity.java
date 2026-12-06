package ua.talos.iam.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "classroom_settings", schema = "iam")
public class ClassroomSettingsEntity {

    @Id
    @Column(name = "id", nullable = false)
    private Short id = 1;

    @Column(name = "classroom_name", length = 128, nullable = false)
    private String classroomName;

    @Column(name = "quick_seat_login_enabled", nullable = false)
    private boolean quickSeatLoginEnabled = true;

    @Column(name = "max_seats", nullable = false)
    private int maxSeats = 32;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ClassroomSettingsEntity() {
    }

    public Short getId() {
        return id;
    }

    public String getClassroomName() {
        return classroomName;
    }

    public void setClassroomName(String classroomName) {
        this.classroomName = classroomName;
    }

    public boolean isQuickSeatLoginEnabled() {
        return quickSeatLoginEnabled;
    }

    public void setQuickSeatLoginEnabled(boolean quickSeatLoginEnabled) {
        this.quickSeatLoginEnabled = quickSeatLoginEnabled;
    }

    public int getMaxSeats() {
        return maxSeats;
    }

    public void setMaxSeats(int maxSeats) {
        this.maxSeats = maxSeats;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
