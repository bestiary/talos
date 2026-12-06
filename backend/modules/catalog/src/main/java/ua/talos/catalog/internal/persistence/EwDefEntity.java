package ua.talos.catalog.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.catalog.api.EwPattern;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "ew_defs", schema = "catalog")
public class EwDefEntity {

    @Id
    private UUID id;

    @Column(name = "code", length = 64, nullable = false, unique = true)
    private String code;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @Column(name = "description", length = 512)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "pattern", length = 32, nullable = false)
    private EwPattern pattern = EwPattern.DOME;

    @Column(name = "radius_m", nullable = false)
    private double radiusM;

    @Column(name = "sector_angle_deg", nullable = false)
    private double sectorAngleDeg = 360.0;

    @Column(name = "jamming_power", nullable = false)
    private double jammingPower;

    @Column(name = "suppresses_uav", nullable = false)
    private boolean suppressesUav;

    @Column(name = "suppresses_fpv", nullable = false)
    private boolean suppressesFpv;

    @Column(name = "suppresses_gnss", nullable = false)
    private boolean suppressesGnss;

    @Column(name = "suppresses_vhf_uhf", nullable = false)
    private boolean suppressesVhfUhf;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected EwDefEntity() {
    }

    public EwDefEntity(
            UUID id,
            String code,
            String name,
            String description,
            EwPattern pattern,
            double radiusM,
            double sectorAngleDeg,
            double jammingPower,
            boolean suppressesUav,
            boolean suppressesFpv,
            boolean suppressesGnss,
            boolean suppressesVhfUhf,
            List<String> tags,
            Instant now
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.description = description;
        this.pattern = pattern == null ? EwPattern.DOME : pattern;
        this.radiusM = radiusM;
        this.sectorAngleDeg = sectorAngleDeg;
        this.jammingPower = jammingPower;
        this.suppressesUav = suppressesUav;
        this.suppressesFpv = suppressesFpv;
        this.suppressesGnss = suppressesGnss;
        this.suppressesVhfUhf = suppressesVhfUhf;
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
    public EwPattern getPattern() { return pattern; }
    public void setPattern(EwPattern pattern) { this.pattern = pattern; }
    public double getRadiusM() { return radiusM; }
    public void setRadiusM(double radiusM) { this.radiusM = radiusM; }
    public double getSectorAngleDeg() { return sectorAngleDeg; }
    public void setSectorAngleDeg(double sectorAngleDeg) { this.sectorAngleDeg = sectorAngleDeg; }
    public double getJammingPower() { return jammingPower; }
    public void setJammingPower(double jammingPower) { this.jammingPower = jammingPower; }
    public boolean isSuppressesUav() { return suppressesUav; }
    public void setSuppressesUav(boolean suppressesUav) { this.suppressesUav = suppressesUav; }
    public boolean isSuppressesFpv() { return suppressesFpv; }
    public void setSuppressesFpv(boolean suppressesFpv) { this.suppressesFpv = suppressesFpv; }
    public boolean isSuppressesGnss() { return suppressesGnss; }
    public void setSuppressesGnss(boolean suppressesGnss) { this.suppressesGnss = suppressesGnss; }
    public boolean isSuppressesVhfUhf() { return suppressesVhfUhf; }
    public void setSuppressesVhfUhf(boolean suppressesVhfUhf) { this.suppressesVhfUhf = suppressesVhfUhf; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
