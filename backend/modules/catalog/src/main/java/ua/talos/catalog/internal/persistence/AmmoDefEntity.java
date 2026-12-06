package ua.talos.catalog.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.catalog.api.AmmoType;
import ua.talos.catalog.api.PenetrationPoint;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "ammo_defs", schema = "catalog")
public class AmmoDefEntity {

    @Id
    private UUID id;

    @Column(name = "code", length = 64, nullable = false, unique = true)
    private String code;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @Column(name = "description", length = 512)
    private String description;

    @Column(name = "caliber_mm", nullable = false)
    private double caliberMm;

    @Enumerated(EnumType.STRING)
    @Column(name = "ammo_type", length = 32, nullable = false)
    private AmmoType ammoType = AmmoType.HE;

    @Column(name = "muzzle_velocity_ms", nullable = false)
    private double muzzleVelocityMs;

    @Column(name = "weight_kg", nullable = false)
    private double weightKg;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "penetration_curve_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<PenetrationPoint> penetrationCurve = new ArrayList<>();

    @Column(name = "blast_radius_m", nullable = false)
    private double blastRadiusM;

    @Column(name = "frag_radius_m", nullable = false)
    private double fragRadiusM;

    @Column(name = "smoke_duration_sec", nullable = false)
    private double smokeDurationSec;

    @Column(name = "smoke_radius_m", nullable = false)
    private double smokeRadiusM;

    @Column(name = "damage_hp", nullable = false)
    private double damageHp;

    @Column(name = "non_lethal", nullable = false)
    private boolean nonLethal;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AmmoDefEntity() {
    }

    public AmmoDefEntity(
            UUID id,
            String code,
            String name,
            String description,
            double caliberMm,
            AmmoType ammoType,
            double muzzleVelocityMs,
            double weightKg,
            List<PenetrationPoint> penetrationCurve,
            double blastRadiusM,
            double fragRadiusM,
            double smokeDurationSec,
            double smokeRadiusM,
            double damageHp,
            boolean nonLethal,
            List<String> tags,
            Instant now
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.description = description;
        this.caliberMm = caliberMm;
        this.ammoType = ammoType == null ? AmmoType.HE : ammoType;
        this.muzzleVelocityMs = muzzleVelocityMs;
        this.weightKg = weightKg;
        this.penetrationCurve = penetrationCurve == null ? new ArrayList<>() : new ArrayList<>(penetrationCurve);
        this.blastRadiusM = blastRadiusM;
        this.fragRadiusM = fragRadiusM;
        this.smokeDurationSec = smokeDurationSec;
        this.smokeRadiusM = smokeRadiusM;
        this.damageHp = damageHp;
        this.nonLethal = nonLethal;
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
    public double getCaliberMm() { return caliberMm; }
    public void setCaliberMm(double caliberMm) { this.caliberMm = caliberMm; }
    public AmmoType getAmmoType() { return ammoType; }
    public void setAmmoType(AmmoType ammoType) { this.ammoType = ammoType; }
    public double getMuzzleVelocityMs() { return muzzleVelocityMs; }
    public void setMuzzleVelocityMs(double muzzleVelocityMs) { this.muzzleVelocityMs = muzzleVelocityMs; }
    public double getWeightKg() { return weightKg; }
    public void setWeightKg(double weightKg) { this.weightKg = weightKg; }
    public List<PenetrationPoint> getPenetrationCurve() { return penetrationCurve; }
    public void setPenetrationCurve(List<PenetrationPoint> penetrationCurve) {
        this.penetrationCurve = penetrationCurve == null ? new ArrayList<>() : new ArrayList<>(penetrationCurve);
    }
    public double getBlastRadiusM() { return blastRadiusM; }
    public void setBlastRadiusM(double blastRadiusM) { this.blastRadiusM = blastRadiusM; }
    public double getFragRadiusM() { return fragRadiusM; }
    public void setFragRadiusM(double fragRadiusM) { this.fragRadiusM = fragRadiusM; }
    public double getSmokeDurationSec() { return smokeDurationSec; }
    public void setSmokeDurationSec(double smokeDurationSec) { this.smokeDurationSec = smokeDurationSec; }
    public double getSmokeRadiusM() { return smokeRadiusM; }
    public void setSmokeRadiusM(double smokeRadiusM) { this.smokeRadiusM = smokeRadiusM; }
    public double getDamageHp() { return damageHp; }
    public void setDamageHp(double damageHp) { this.damageHp = damageHp; }
    public boolean isNonLethal() { return nonLethal; }
    public void setNonLethal(boolean nonLethal) { this.nonLethal = nonLethal; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
