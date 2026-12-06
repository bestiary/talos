package ua.talos.assets.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import ua.talos.assets.api.TextureCategory;
import ua.talos.assets.api.TextureMapSlot;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "texture_packs", schema = "assets")
public class TexturePackEntity {

    @Id
    private UUID id;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @Column(name = "description", length = 512)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 32, nullable = false)
    private TextureCategory category = TextureCategory.CAMO;

    @Column(name = "albedo_path", length = 512)
    private String albedoPath;

    @Column(name = "normal_path", length = 512)
    private String normalPath;

    @Column(name = "roughness_metalness_path", length = 512)
    private String roughnessMetalnessPath;

    @Column(name = "thermal_path", length = 512)
    private String thermalPath;

    @Column(name = "base_color_hex", length = 16, nullable = false)
    private String baseColorHex = "#6b7280";

    @Column(name = "roughness_factor", nullable = false)
    private double roughnessFactor = 0.75;

    @Column(name = "metalness_factor", nullable = false)
    private double metalnessFactor = 0.15;

    @Column(name = "thermal_heat_level", nullable = false)
    private double thermalHeatLevel = 0.35;

    @Column(name = "created_by", length = 64, nullable = false)
    private String createdBy = "system";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TexturePackEntity() {
    }

    public TexturePackEntity(
            UUID id,
            String name,
            String description,
            TextureCategory category,
            String baseColorHex,
            double roughnessFactor,
            double metalnessFactor,
            double thermalHeatLevel,
            String createdBy,
            Instant now
    ) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.category = category == null ? TextureCategory.CAMO : category;
        this.baseColorHex = (baseColorHex == null || baseColorHex.isBlank()) ? "#6b7280" : baseColorHex;
        this.roughnessFactor = roughnessFactor;
        this.metalnessFactor = metalnessFactor;
        this.thermalHeatLevel = thermalHeatLevel;
        this.createdBy = createdBy == null ? "system" : createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public String getMapPath(TextureMapSlot slot) {
        return switch (slot) {
            case ALBEDO -> albedoPath;
            case NORMAL -> normalPath;
            case ROUGHNESS_METALNESS -> roughnessMetalnessPath;
            case THERMAL -> thermalPath;
        };
    }

    public void setMapPath(TextureMapSlot slot, String path) {
        switch (slot) {
            case ALBEDO -> this.albedoPath = path;
            case NORMAL -> this.normalPath = path;
            case ROUGHNESS_METALNESS -> this.roughnessMetalnessPath = path;
            case THERMAL -> this.thermalPath = path;
        }
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public TextureCategory getCategory() { return category; }
    public void setCategory(TextureCategory category) { this.category = category; }
    public String getAlbedoPath() { return albedoPath; }
    public void setAlbedoPath(String albedoPath) { this.albedoPath = albedoPath; }
    public String getNormalPath() { return normalPath; }
    public void setNormalPath(String normalPath) { this.normalPath = normalPath; }
    public String getRoughnessMetalnessPath() { return roughnessMetalnessPath; }
    public void setRoughnessMetalnessPath(String roughnessMetalnessPath) { this.roughnessMetalnessPath = roughnessMetalnessPath; }
    public String getThermalPath() { return thermalPath; }
    public void setThermalPath(String thermalPath) { this.thermalPath = thermalPath; }
    public String getBaseColorHex() { return baseColorHex; }
    public void setBaseColorHex(String baseColorHex) { this.baseColorHex = baseColorHex; }
    public double getRoughnessFactor() { return roughnessFactor; }
    public void setRoughnessFactor(double roughnessFactor) { this.roughnessFactor = roughnessFactor; }
    public double getMetalnessFactor() { return metalnessFactor; }
    public void setMetalnessFactor(double metalnessFactor) { this.metalnessFactor = metalnessFactor; }
    public double getThermalHeatLevel() { return thermalHeatLevel; }
    public void setThermalHeatLevel(double thermalHeatLevel) { this.thermalHeatLevel = thermalHeatLevel; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
