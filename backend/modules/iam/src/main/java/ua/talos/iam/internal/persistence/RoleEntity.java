package ua.talos.iam.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.talos.iam.api.RoleCode;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "roles", schema = "iam")
public class RoleEntity {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "code", length = 32, nullable = false)
    private RoleCode code;

    @Column(name = "name_uk", length = 128, nullable = false)
    private String nameUk;

    @Column(name = "name_en", length = 128, nullable = false)
    private String nameEn;

    @Column(name = "description_uk", length = 512, nullable = false)
    private String descriptionUk;

    @Column(name = "description_en", length = 512, nullable = false)
    private String descriptionEn;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "permissions_jsonb", columnDefinition = "jsonb", nullable = false)
    private List<String> permissions = new ArrayList<>();

    protected RoleEntity() {
    }

    public RoleCode getCode() {
        return code;
    }

    public String getNameUk() {
        return nameUk;
    }

    public String getNameEn() {
        return nameEn;
    }

    public String getDescriptionUk() {
        return descriptionUk;
    }

    public String getDescriptionEn() {
        return descriptionEn;
    }

    public List<String> getPermissions() {
        return permissions;
    }
}
