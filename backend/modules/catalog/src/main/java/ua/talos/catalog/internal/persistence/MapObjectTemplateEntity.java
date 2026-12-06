package ua.talos.catalog.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.catalog.api.MapObjectCategory;
import ua.talos.catalog.api.MapObjectPhysics;
import ua.talos.catalog.api.VectorStyle;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "map_object_templates", schema = "catalog")
public class MapObjectTemplateEntity {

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
    private MapObjectCategory category = MapObjectCategory.OTHER;

    @Column(name = "sidc_20", length = 20)
    private String sidc20;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vector_style_jsonb", columnDefinition = "jsonb", nullable = false)
    private VectorStyle vectorStyle = VectorStyle.defaultStyle();

    @Column(name = "default_asset_id")
    private UUID defaultAssetId;

    @Column(name = "default_material_id")
    private UUID defaultMaterialId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "physics_jsonb", columnDefinition = "jsonb", nullable = false)
    private MapObjectPhysics physics = MapObjectPhysics.defaultPhysics();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_by", length = 64, nullable = false)
    private String createdBy = "system";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MapObjectTemplateEntity() {
    }

    public MapObjectTemplateEntity(
            UUID id,
            String code,
            String name,
            String description,
            MapObjectCategory category,
            String sidc20,
            VectorStyle vectorStyle,
            UUID defaultAssetId,
            UUID defaultMaterialId,
            MapObjectPhysics physics,
            List<String> tags,
            String createdBy,
            Instant now
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.description = description;
        this.category = category == null ? MapObjectCategory.OTHER : category;
        this.sidc20 = sidc20;
        this.vectorStyle = vectorStyle == null ? VectorStyle.defaultStyle() : vectorStyle;
        this.defaultAssetId = defaultAssetId;
        this.defaultMaterialId = defaultMaterialId;
        this.physics = physics == null ? MapObjectPhysics.defaultPhysics() : physics;
        this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags);
        this.createdBy = createdBy == null ? "system" : createdBy;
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
    public MapObjectCategory getCategory() { return category; }
    public void setCategory(MapObjectCategory category) { this.category = category; }
    public String getSidc20() { return sidc20; }
    public void setSidc20(String sidc20) { this.sidc20 = sidc20; }
    public VectorStyle getVectorStyle() { return vectorStyle; }
    public void setVectorStyle(VectorStyle vectorStyle) { this.vectorStyle = vectorStyle == null ? VectorStyle.defaultStyle() : vectorStyle; }
    public UUID getDefaultAssetId() { return defaultAssetId; }
    public void setDefaultAssetId(UUID defaultAssetId) { this.defaultAssetId = defaultAssetId; }
    public UUID getDefaultMaterialId() { return defaultMaterialId; }
    public void setDefaultMaterialId(UUID defaultMaterialId) { this.defaultMaterialId = defaultMaterialId; }
    public MapObjectPhysics getPhysics() { return physics; }
    public void setPhysics(MapObjectPhysics physics) { this.physics = physics == null ? MapObjectPhysics.defaultPhysics() : physics; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags); }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
