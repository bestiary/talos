package ua.talos.symbology.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "sidc_translations_ua", schema = "symbology")
public class SidcTranslationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scope", length = 32, nullable = false)
    private String scope;

    @Column(name = "symbol_set", length = 4, nullable = false)
    private String symbolSet;

    @Column(name = "code", length = 32, nullable = false)
    private String code;

    @Column(name = "name_uk", length = 256, nullable = false)
    private String nameUk;

    @Column(name = "name_en", length = 256, nullable = false)
    private String nameEn;

    @Column(name = "keywords_uk", length = 512, nullable = false)
    private String keywordsUk;

    protected SidcTranslationEntity() {
    }

    public SidcTranslationEntity(String scope, String symbolSet, String code, String nameUk, String nameEn, String keywordsUk) {
        this.scope = scope;
        this.symbolSet = symbolSet == null ? "" : symbolSet;
        this.code = code;
        this.nameUk = nameUk;
        this.nameEn = nameEn;
        this.keywordsUk = keywordsUk == null ? "" : keywordsUk;
    }

    public Long getId() { return id; }
    public String getScope() { return scope; }
    public String getSymbolSet() { return symbolSet; }
    public String getCode() { return code; }
    public String getNameUk() { return nameUk; }
    public void setNameUk(String nameUk) { this.nameUk = nameUk; }
    public String getNameEn() { return nameEn; }
    public void setNameEn(String nameEn) { this.nameEn = nameEn; }
    public String getKeywordsUk() { return keywordsUk; }
    public void setKeywordsUk(String keywordsUk) { this.keywordsUk = keywordsUk; }
}
