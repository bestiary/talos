package ua.talos.catalog.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.catalog.api.GuidanceType;
import ua.talos.catalog.api.WeaponCategory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "weapon_defs", schema = "catalog")
public class WeaponDefEntity {

    @Id
    private UUID id;

    @Column(name = "code", length = 64, nullable = false, unique = true)
    private String code;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @Column(name = "description", length = 512)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 32, nullable = false)
    private WeaponCategory category = WeaponCategory.SMALL_ARMS;

    @Enumerated(EnumType.STRING)
    @Column(name = "guidance_type", length = 32, nullable = false)
    private GuidanceType guidanceType = GuidanceType.MANUAL;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "compatible_ammo_ids_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<UUID> compatibleAmmoIds = new ArrayList<>();

    @Column(name = "min_range_m", nullable = false)
    private double minRangeM;

    @Column(name = "effective_range_m", nullable = false)
    private double effectiveRangeM;

    @Column(name = "max_range_m", nullable = false)
    private double maxRangeM;

    @Column(name = "rate_of_fire_rpm", nullable = false)
    private double rateOfFireRpm;

    @Column(name = "burst_size", nullable = false)
    private int burstSize = 1;

    @Column(name = "reload_time_sec", nullable = false)
    private double reloadTimeSec;

    @Column(name = "cep_m", nullable = false)
    private double cepM;

    @Column(name = "stabilized", nullable = false)
    private boolean stabilized;

    @Column(name = "indirect_fire", nullable = false)
    private boolean indirectFire;

    @Column(name = "projectile_flight_speed_ms", nullable = false)
    private double projectileFlightSpeedMs;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WeaponDefEntity() {
    }

    public WeaponDefEntity(
            UUID id,
            String code,
            String name,
            String description,
            WeaponCategory category,
            GuidanceType guidanceType,
            List<UUID> compatibleAmmoIds,
            double minRangeM,
            double effectiveRangeM,
            double maxRangeM,
            double rateOfFireRpm,
            int burstSize,
            double reloadTimeSec,
            double cepM,
            boolean stabilized,
            boolean indirectFire,
            double projectileFlightSpeedMs,
            List<String> tags,
            Instant now
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.description = description;
        this.category = category == null ? WeaponCategory.SMALL_ARMS : category;
        this.guidanceType = guidanceType == null ? GuidanceType.MANUAL : guidanceType;
        this.compatibleAmmoIds = compatibleAmmoIds == null ? new ArrayList<>() : new ArrayList<>(compatibleAmmoIds);
        this.minRangeM = minRangeM;
        this.effectiveRangeM = effectiveRangeM;
        this.maxRangeM = maxRangeM;
        this.rateOfFireRpm = rateOfFireRpm;
        this.burstSize = Math.max(1, burstSize);
        this.reloadTimeSec = reloadTimeSec;
        this.cepM = cepM;
        this.stabilized = stabilized;
        this.indirectFire = indirectFire;
        this.projectileFlightSpeedMs = projectileFlightSpeedMs;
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
    public WeaponCategory getCategory() { return category; }
    public void setCategory(WeaponCategory category) { this.category = category; }
    public GuidanceType getGuidanceType() { return guidanceType; }
    public void setGuidanceType(GuidanceType guidanceType) { this.guidanceType = guidanceType; }
    public List<UUID> getCompatibleAmmoIds() { return compatibleAmmoIds; }
    public void setCompatibleAmmoIds(List<UUID> compatibleAmmoIds) {
        this.compatibleAmmoIds = compatibleAmmoIds == null ? new ArrayList<>() : new ArrayList<>(compatibleAmmoIds);
    }
    public double getMinRangeM() { return minRangeM; }
    public void setMinRangeM(double minRangeM) { this.minRangeM = minRangeM; }
    public double getEffectiveRangeM() { return effectiveRangeM; }
    public void setEffectiveRangeM(double effectiveRangeM) { this.effectiveRangeM = effectiveRangeM; }
    public double getMaxRangeM() { return maxRangeM; }
    public void setMaxRangeM(double maxRangeM) { this.maxRangeM = maxRangeM; }
    public double getRateOfFireRpm() { return rateOfFireRpm; }
    public void setRateOfFireRpm(double rateOfFireRpm) { this.rateOfFireRpm = rateOfFireRpm; }
    public int getBurstSize() { return burstSize; }
    public void setBurstSize(int burstSize) { this.burstSize = burstSize; }
    public double getReloadTimeSec() { return reloadTimeSec; }
    public void setReloadTimeSec(double reloadTimeSec) { this.reloadTimeSec = reloadTimeSec; }
    public double getCepM() { return cepM; }
    public void setCepM(double cepM) { this.cepM = cepM; }
    public boolean isStabilized() { return stabilized; }
    public void setStabilized(boolean stabilized) { this.stabilized = stabilized; }
    public boolean isIndirectFire() { return indirectFire; }
    public void setIndirectFire(boolean indirectFire) { this.indirectFire = indirectFire; }
    public double getProjectileFlightSpeedMs() { return projectileFlightSpeedMs; }
    public void setProjectileFlightSpeedMs(double projectileFlightSpeedMs) { this.projectileFlightSpeedMs = projectileFlightSpeedMs; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
