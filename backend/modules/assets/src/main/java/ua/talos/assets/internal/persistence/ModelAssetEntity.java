package ua.talos.assets.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.assets.api.AssetCategory;
import ua.talos.assets.api.DamageState;
import ua.talos.assets.api.HitboxSpec;
import ua.talos.assets.api.NodeMapping;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "model_assets", schema = "assets")
public class ModelAssetEntity {

    @Id
    private UUID id;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 32, nullable = false)
    private AssetCategory category = AssetCategory.OTHER;

    @Enumerated(EnumType.STRING)
    @Column(name = "damage_state", length = 16, nullable = false)
    private DamageState damageState = DamageState.INTACT;

    @Column(name = "glb_path", length = 512, nullable = false)
    private String glbPath;

    @Column(name = "original_filename", length = 256, nullable = false)
    private String originalFilename;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(name = "sha256", length = 64, nullable = false)
    private String sha256;

    @Column(name = "polygon_count", nullable = false)
    private int polygonCount;

    @Column(name = "mesh_count", nullable = false)
    private int meshCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "material_slots_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> materialSlots = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "node_names_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> nodeNames = new ArrayList<>();

    @Column(name = "thumbnail_path", length = 512)
    private String thumbnailPath;

    @Column(name = "scale", nullable = false)
    private double scale = 1.0;

    @Column(name = "rotation_offset_deg", nullable = false)
    private double rotationOffsetDeg = 0.0;

    @Column(name = "pivot_y", nullable = false)
    private double pivotY = 0.0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "node_mapping_jsonb", columnDefinition = "jsonb", nullable = false)
    private NodeMapping nodeMapping = NodeMapping.empty();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "hitbox_jsonb", columnDefinition = "jsonb", nullable = false)
    private HitboxSpec hitbox = HitboxSpec.defaultSpec();

    @Column(name = "intact_asset_id")
    private UUID intactAssetId;

    @Column(name = "damaged_asset_id")
    private UUID damagedAssetId;

    @Column(name = "destroyed_asset_id")
    private UUID destroyedAssetId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_by", length = 64, nullable = false)
    private String createdBy = "system";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ModelAssetEntity() {
    }

    public ModelAssetEntity(
            UUID id,
            String name,
            AssetCategory category,
            DamageState damageState,
            String glbPath,
            String originalFilename,
            long fileSizeBytes,
            String sha256,
            int polygonCount,
            int meshCount,
            List<String> materialSlots,
            List<String> nodeNames,
            String thumbnailPath,
            double scale,
            double rotationOffsetDeg,
            double pivotY,
            NodeMapping nodeMapping,
            HitboxSpec hitbox,
            List<String> tags,
            String createdBy,
            Instant now
    ) {
        this.id = id;
        this.name = name;
        this.category = category == null ? AssetCategory.OTHER : category;
        this.damageState = damageState == null ? DamageState.INTACT : damageState;
        this.glbPath = glbPath;
        this.originalFilename = originalFilename;
        this.fileSizeBytes = fileSizeBytes;
        this.sha256 = sha256;
        this.polygonCount = polygonCount;
        this.meshCount = meshCount;
        this.materialSlots = materialSlots == null ? new ArrayList<>() : new ArrayList<>(materialSlots);
        this.nodeNames = nodeNames == null ? new ArrayList<>() : new ArrayList<>(nodeNames);
        this.thumbnailPath = thumbnailPath;
        this.scale = scale;
        this.rotationOffsetDeg = rotationOffsetDeg;
        this.pivotY = pivotY;
        this.nodeMapping = nodeMapping == null ? NodeMapping.empty() : nodeMapping;
        this.hitbox = hitbox == null ? HitboxSpec.defaultSpec() : hitbox;
        this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags);
        this.createdBy = createdBy == null ? "system" : createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public AssetCategory getCategory() { return category; }
    public void setCategory(AssetCategory category) { this.category = category; }
    public DamageState getDamageState() { return damageState; }
    public void setDamageState(DamageState damageState) { this.damageState = damageState; }
    public String getGlbPath() { return glbPath; }
    public String getOriginalFilename() { return originalFilename; }
    public long getFileSizeBytes() { return fileSizeBytes; }
    public String getSha256() { return sha256; }
    public int getPolygonCount() { return polygonCount; }
    public int getMeshCount() { return meshCount; }
    public List<String> getMaterialSlots() { return materialSlots; }
    public List<String> getNodeNames() { return nodeNames; }
    public String getThumbnailPath() { return thumbnailPath; }
    public void setThumbnailPath(String thumbnailPath) { this.thumbnailPath = thumbnailPath; }
    public double getScale() { return scale; }
    public void setScale(double scale) { this.scale = scale; }
    public double getRotationOffsetDeg() { return rotationOffsetDeg; }
    public void setRotationOffsetDeg(double rotationOffsetDeg) { this.rotationOffsetDeg = rotationOffsetDeg; }
    public double getPivotY() { return pivotY; }
    public void setPivotY(double pivotY) { this.pivotY = pivotY; }
    public NodeMapping getNodeMapping() { return nodeMapping; }
    public void setNodeMapping(NodeMapping nodeMapping) { this.nodeMapping = nodeMapping == null ? NodeMapping.empty() : nodeMapping; }
    public HitboxSpec getHitbox() { return hitbox; }
    public void setHitbox(HitboxSpec hitbox) { this.hitbox = hitbox == null ? HitboxSpec.defaultSpec() : hitbox; }
    public UUID getIntactAssetId() { return intactAssetId; }
    public void setIntactAssetId(UUID intactAssetId) { this.intactAssetId = intactAssetId; }
    public UUID getDamagedAssetId() { return damagedAssetId; }
    public void setDamagedAssetId(UUID damagedAssetId) { this.damagedAssetId = damagedAssetId; }
    public UUID getDestroyedAssetId() { return destroyedAssetId; }
    public void setDestroyedAssetId(UUID destroyedAssetId) { this.destroyedAssetId = destroyedAssetId; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags); }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
