package ua.talos.symbology.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.symbology.api.SymbologyStandard;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "saved_symbols", schema = "symbology")
public class SavedSymbolEntity {

    @Id
    private UUID id;

    @Column(name = "name", length = 160, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "standard", length = 16, nullable = false)
    private SymbologyStandard standard = SymbologyStandard.APP6;

    @Column(name = "sidc_20", length = 20, nullable = false)
    private String sidc20;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "amplifiers_jsonb", columnDefinition = "jsonb", nullable = false)
    private Map<String, String> amplifiers = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> tags = new ArrayList<>();

    @Column(name = "category", length = 64)
    private String category;

    @Column(name = "notes", length = 512)
    private String notes;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "owner_username", length = 64, nullable = false)
    private String ownerUsername;

    @Column(name = "is_system_preset", nullable = false)
    private boolean systemPreset;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SavedSymbolEntity() {
    }

    public SavedSymbolEntity(
            UUID id,
            String name,
            SymbologyStandard standard,
            String sidc20,
            Map<String, String> amplifiers,
            List<String> tags,
            String category,
            String notes,
            UUID ownerId,
            String ownerUsername,
            boolean systemPreset,
            Instant now
    ) {
        this.id = id;
        this.name = name;
        this.standard = standard;
        this.sidc20 = sidc20;
        this.amplifiers = amplifiers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(amplifiers);
        this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags);
        this.category = category;
        this.notes = notes;
        this.ownerId = ownerId;
        this.ownerUsername = ownerUsername;
        this.systemPreset = systemPreset;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public SymbologyStandard getStandard() { return standard; }
    public void setStandard(SymbologyStandard standard) { this.standard = standard; }
    public String getSidc20() { return sidc20; }
    public void setSidc20(String sidc20) { this.sidc20 = sidc20; }
    public Map<String, String> getAmplifiers() { return amplifiers; }
    public void setAmplifiers(Map<String, String> amplifiers) { this.amplifiers = new LinkedHashMap<>(amplifiers); }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = new ArrayList<>(tags); }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public UUID getOwnerId() { return ownerId; }
    public String getOwnerUsername() { return ownerUsername; }
    public boolean isSystemPreset() { return systemPreset; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
