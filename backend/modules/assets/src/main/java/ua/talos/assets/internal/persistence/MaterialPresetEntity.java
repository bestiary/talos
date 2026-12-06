package ua.talos.assets.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.assets.api.SlotMaterialOverride;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "material_presets", schema = "assets")
public class MaterialPresetEntity {

    @Id
    private UUID id;

    @Column(name = "model_id", nullable = false)
    private UUID modelId;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "slot_overrides_jsonb", columnDefinition = "jsonb", nullable = false)
    private Map<String, SlotMaterialOverride> slotOverrides = new LinkedHashMap<>();

    @Column(name = "is_default", nullable = false)
    private boolean defaultPreset;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MaterialPresetEntity() {
    }

    public MaterialPresetEntity(
            UUID id,
            UUID modelId,
            String name,
            Map<String, SlotMaterialOverride> slotOverrides,
            boolean defaultPreset,
            Instant now
    ) {
        this.id = id;
        this.modelId = modelId;
        this.name = name;
        this.slotOverrides = slotOverrides == null ? new LinkedHashMap<>() : new LinkedHashMap<>(slotOverrides);
        this.defaultPreset = defaultPreset;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getModelId() { return modelId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Map<String, SlotMaterialOverride> getSlotOverrides() { return slotOverrides; }
    public void setSlotOverrides(Map<String, SlotMaterialOverride> slotOverrides) {
        this.slotOverrides = slotOverrides == null ? new LinkedHashMap<>() : new LinkedHashMap<>(slotOverrides);
    }
    public boolean isDefaultPreset() { return defaultPreset; }
    public void setDefaultPreset(boolean defaultPreset) { this.defaultPreset = defaultPreset; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
