package ua.talos.catalog.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "comms_defs", schema = "catalog")
public class CommsDefEntity {

    @Id
    private UUID id;

    @Column(name = "code", length = 64, nullable = false, unique = true)
    private String code;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @Column(name = "description", length = 512)
    private String description;

    @Column(name = "frequency_band", length = 64, nullable = false)
    private String frequencyBand = "VHF";

    @Column(name = "power_watts", nullable = false)
    private double powerWatts;

    @Column(name = "max_range_km", nullable = false)
    private double maxRangeKm;

    @Column(name = "ew_resistance", nullable = false)
    private double ewResistance;

    @Column(name = "encrypted", nullable = false)
    private boolean encrypted = true;

    @Column(name = "can_relay", nullable = false)
    private boolean canRelay;

    @Column(name = "uav_relay_capable", nullable = false)
    private boolean uavRelayCapable;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CommsDefEntity() {
    }

    public CommsDefEntity(
            UUID id,
            String code,
            String name,
            String description,
            String frequencyBand,
            double powerWatts,
            double maxRangeKm,
            double ewResistance,
            boolean encrypted,
            boolean canRelay,
            boolean uavRelayCapable,
            List<String> tags,
            Instant now
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.description = description;
        this.frequencyBand = (frequencyBand == null || frequencyBand.isBlank()) ? "VHF" : frequencyBand;
        this.powerWatts = powerWatts;
        this.maxRangeKm = maxRangeKm;
        this.ewResistance = ewResistance;
        this.encrypted = encrypted;
        this.canRelay = canRelay;
        this.uavRelayCapable = uavRelayCapable;
        this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags);
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getFrequencyBand() { return frequencyBand; }
    public void setFrequencyBand(String frequencyBand) { this.frequencyBand = frequencyBand; }
    public double getPowerWatts() { return powerWatts; }
    public void setPowerWatts(double powerWatts) { this.powerWatts = powerWatts; }
    public double getMaxRangeKm() { return maxRangeKm; }
    public void setMaxRangeKm(double maxRangeKm) { this.maxRangeKm = maxRangeKm; }
    public double getEwResistance() { return ewResistance; }
    public void setEwResistance(double ewResistance) { this.ewResistance = ewResistance; }
    public boolean isEncrypted() { return encrypted; }
    public void setEncrypted(boolean encrypted) { this.encrypted = encrypted; }
    public boolean isCanRelay() { return canRelay; }
    public void setCanRelay(boolean canRelay) { this.canRelay = canRelay; }
    public boolean isUavRelayCapable() { return uavRelayCapable; }
    public void setUavRelayCapable(boolean uavRelayCapable) { this.uavRelayCapable = uavRelayCapable; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
