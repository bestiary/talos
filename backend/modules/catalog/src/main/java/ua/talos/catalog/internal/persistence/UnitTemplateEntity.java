package ua.talos.catalog.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.catalog.api.ArmorProfile;
import ua.talos.catalog.api.EquipmentSlots;
import ua.talos.catalog.api.MobilityProfile;
import ua.talos.catalog.api.UnitCapabilities;
import ua.talos.catalog.api.UnitCategory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "unit_templates", schema = "catalog")
public class UnitTemplateEntity {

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
    private UnitCategory category = UnitCategory.INFANTRY;

    @Column(name = "sidc_20", length = 20, nullable = false)
    private String sidc20;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "default_amplifiers_jsonb", columnDefinition = "jsonb", nullable = false)
    private Map<String, String> defaultAmplifiers = new LinkedHashMap<>();

    @Column(name = "default_asset_id")
    private UUID defaultAssetId;

    @Column(name = "default_material_id")
    private UUID defaultMaterialId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "armor_jsonb", columnDefinition = "jsonb", nullable = false)
    private ArmorProfile armor = ArmorProfile.defaultProfile();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "mobility_jsonb", columnDefinition = "jsonb", nullable = false)
    private MobilityProfile mobility = MobilityProfile.defaultProfile();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "equipment_jsonb", columnDefinition = "jsonb", nullable = false)
    private EquipmentSlots equipment = EquipmentSlots.empty();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "capabilities_jsonb", columnDefinition = "jsonb", nullable = false)
    private UnitCapabilities capabilities = UnitCapabilities.empty();

    @Column(name = "optical_signature", nullable = false)
    private double opticalSignature = 0.6;

    @Column(name = "thermal_signature", nullable = false)
    private double thermalSignature = 0.5;

    @Column(name = "radar_cross_section_m2", nullable = false)
    private double radarCrossSectionM2 = 5.0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_by", length = 64, nullable = false)
    private String createdBy = "system";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UnitTemplateEntity() {
    }

    public UnitTemplateEntity(
            UUID id,
            String code,
            String name,
            String description,
            UnitCategory category,
            String sidc20,
            Map<String, String> defaultAmplifiers,
            UUID defaultAssetId,
            UUID defaultMaterialId,
            ArmorProfile armor,
            MobilityProfile mobility,
            EquipmentSlots equipment,
            UnitCapabilities capabilities,
            double opticalSignature,
            double thermalSignature,
            double radarCrossSectionM2,
            List<String> tags,
            String createdBy,
            Instant now
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.description = description;
        this.category = category == null ? UnitCategory.INFANTRY : category;
        this.sidc20 = sidc20;
        this.defaultAmplifiers = defaultAmplifiers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(defaultAmplifiers);
        this.defaultAssetId = defaultAssetId;
        this.defaultMaterialId = defaultMaterialId;
        this.armor = armor == null ? ArmorProfile.defaultProfile() : armor;
        this.mobility = mobility == null ? MobilityProfile.defaultProfile() : mobility;
        this.equipment = equipment == null ? EquipmentSlots.empty() : equipment;
        this.capabilities = capabilities == null ? UnitCapabilities.empty() : capabilities;
        this.opticalSignature = opticalSignature;
        this.thermalSignature = thermalSignature;
        this.radarCrossSectionM2 = radarCrossSectionM2;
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
    public UnitCategory getCategory() { return category; }
    public void setCategory(UnitCategory category) { this.category = category; }
    public String getSidc20() { return sidc20; }
    public void setSidc20(String sidc20) { this.sidc20 = sidc20; }
    public Map<String, String> getDefaultAmplifiers() { return defaultAmplifiers; }
    public void setDefaultAmplifiers(Map<String, String> defaultAmplifiers) {
        this.defaultAmplifiers = defaultAmplifiers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(defaultAmplifiers);
    }
    public UUID getDefaultAssetId() { return defaultAssetId; }
    public void setDefaultAssetId(UUID defaultAssetId) { this.defaultAssetId = defaultAssetId; }
    public UUID getDefaultMaterialId() { return defaultMaterialId; }
    public void setDefaultMaterialId(UUID defaultMaterialId) { this.defaultMaterialId = defaultMaterialId; }
    public ArmorProfile getArmor() { return armor; }
    public void setArmor(ArmorProfile armor) { this.armor = armor == null ? ArmorProfile.defaultProfile() : armor; }
    public MobilityProfile getMobility() { return mobility; }
    public void setMobility(MobilityProfile mobility) { this.mobility = mobility == null ? MobilityProfile.defaultProfile() : mobility; }
    public EquipmentSlots getEquipment() { return equipment; }
    public void setEquipment(EquipmentSlots equipment) { this.equipment = equipment == null ? EquipmentSlots.empty() : equipment; }
    public UnitCapabilities getCapabilities() { return capabilities; }
    public void setCapabilities(UnitCapabilities capabilities) { this.capabilities = capabilities == null ? UnitCapabilities.empty() : capabilities; }
    public double getOpticalSignature() { return opticalSignature; }
    public void setOpticalSignature(double opticalSignature) { this.opticalSignature = opticalSignature; }
    public double getThermalSignature() { return thermalSignature; }
    public void setThermalSignature(double thermalSignature) { this.thermalSignature = thermalSignature; }
    public double getRadarCrossSectionM2() { return radarCrossSectionM2; }
    public void setRadarCrossSectionM2(double radarCrossSectionM2) { this.radarCrossSectionM2 = radarCrossSectionM2; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags); }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
