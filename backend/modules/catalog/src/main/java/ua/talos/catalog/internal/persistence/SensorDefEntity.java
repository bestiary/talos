package ua.talos.catalog.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.catalog.api.SensorType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "sensor_defs", schema = "catalog")
public class SensorDefEntity {

    @Id
    private UUID id;

    @Column(name = "code", length = 64, nullable = false, unique = true)
    private String code;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @Column(name = "description", length = 512)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "sensor_type", length = 32, nullable = false)
    private SensorType sensorType = SensorType.OPTICAL;

    @Column(name = "detection_range_m", nullable = false)
    private double detectionRangeM;

    @Column(name = "recognition_range_m", nullable = false)
    private double recognitionRangeM;

    @Column(name = "identification_range_m", nullable = false)
    private double identificationRangeM;

    @Column(name = "fov_deg", nullable = false)
    private double fovDeg;

    @Column(name = "night_effectiveness", nullable = false)
    private double nightEffectiveness;

    @Column(name = "foliage_penetration", nullable = false)
    private double foliagePenetration;

    @Column(name = "smoke_weather_penetration", nullable = false)
    private double smokeWeatherPenetration;

    @Column(name = "detects_footprints", nullable = false)
    private boolean detectsFootprints;

    @Column(name = "passive", nullable = false)
    private boolean passive = true;

    @Column(name = "requires_los", nullable = false)
    private boolean requiresLos = true;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SensorDefEntity() {
    }

    public SensorDefEntity(
            UUID id,
            String code,
            String name,
            String description,
            SensorType sensorType,
            double detectionRangeM,
            double recognitionRangeM,
            double identificationRangeM,
            double fovDeg,
            double nightEffectiveness,
            double foliagePenetration,
            double smokeWeatherPenetration,
            boolean detectsFootprints,
            boolean passive,
            boolean requiresLos,
            List<String> tags,
            Instant now
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.description = description;
        this.sensorType = sensorType == null ? SensorType.OPTICAL : sensorType;
        this.detectionRangeM = detectionRangeM;
        this.recognitionRangeM = recognitionRangeM;
        this.identificationRangeM = identificationRangeM;
        this.fovDeg = fovDeg;
        this.nightEffectiveness = nightEffectiveness;
        this.foliagePenetration = foliagePenetration;
        this.smokeWeatherPenetration = smokeWeatherPenetration;
        this.detectsFootprints = detectsFootprints;
        this.passive = passive;
        this.requiresLos = requiresLos;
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
    public SensorType getSensorType() { return sensorType; }
    public void setSensorType(SensorType sensorType) { this.sensorType = sensorType; }
    public double getDetectionRangeM() { return detectionRangeM; }
    public void setDetectionRangeM(double detectionRangeM) { this.detectionRangeM = detectionRangeM; }
    public double getRecognitionRangeM() { return recognitionRangeM; }
    public void setRecognitionRangeM(double recognitionRangeM) { this.recognitionRangeM = recognitionRangeM; }
    public double getIdentificationRangeM() { return identificationRangeM; }
    public void setIdentificationRangeM(double identificationRangeM) { this.identificationRangeM = identificationRangeM; }
    public double getFovDeg() { return fovDeg; }
    public void setFovDeg(double fovDeg) { this.fovDeg = fovDeg; }
    public double getNightEffectiveness() { return nightEffectiveness; }
    public void setNightEffectiveness(double nightEffectiveness) { this.nightEffectiveness = nightEffectiveness; }
    public double getFoliagePenetration() { return foliagePenetration; }
    public void setFoliagePenetration(double foliagePenetration) { this.foliagePenetration = foliagePenetration; }
    public double getSmokeWeatherPenetration() { return smokeWeatherPenetration; }
    public void setSmokeWeatherPenetration(double smokeWeatherPenetration) { this.smokeWeatherPenetration = smokeWeatherPenetration; }
    public boolean isDetectsFootprints() { return detectsFootprints; }
    public void setDetectsFootprints(boolean detectsFootprints) { this.detectsFootprints = detectsFootprints; }
    public boolean isPassive() { return passive; }
    public void setPassive(boolean passive) { this.passive = passive; }
    public boolean isRequiresLos() { return requiresLos; }
    public void setRequiresLos(boolean requiresLos) { this.requiresLos = requiresLos; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
