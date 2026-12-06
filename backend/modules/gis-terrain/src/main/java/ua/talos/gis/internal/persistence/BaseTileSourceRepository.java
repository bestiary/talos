package ua.talos.gis.internal.persistence;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ua.talos.gis.api.BaseTileSourceDto;
import ua.talos.gis.api.TileSourceCategory;
import ua.talos.gis.api.TileSourceKind;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class BaseTileSourceRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static final RowMapper<BaseTileSourceDto> ROW_MAPPER = (rs, rowNum) -> new BaseTileSourceDto(
            rs.getObject("id", UUID.class),
            rs.getString("code"),
            rs.getString("name"),
            TileSourceKind.valueOf(rs.getString("kind")),
            TileSourceCategory.valueOf(rs.getString("category")),
            rs.getString("url_template"),
            rs.getString("attribution"),
            rs.getInt("min_zoom"),
            rs.getInt("max_zoom"),
            rs.getBoolean("enabled"),
            rs.getBoolean("is_default")
    );

    public BaseTileSourceRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<BaseTileSourceDto> findAll() {
        return jdbc.query(
                """
                SELECT id, code, name, kind, category, url_template, attribution,
                       min_zoom, max_zoom, enabled, is_default
                FROM gis.base_tile_sources
                ORDER BY is_default DESC, category ASC, name ASC
                """,
                ROW_MAPPER
        );
    }

    public Optional<BaseTileSourceDto> findById(UUID id) {
        List<BaseTileSourceDto> rows = jdbc.query(
                """
                SELECT id, code, name, kind, category, url_template, attribution,
                       min_zoom, max_zoom, enabled, is_default
                FROM gis.base_tile_sources
                WHERE id = :id
                """,
                Map.of("id", id),
                ROW_MAPPER
        );
        return rows.stream().findFirst();
    }

    public Optional<BaseTileSourceDto> findByCode(String code) {
        List<BaseTileSourceDto> rows = jdbc.query(
                """
                SELECT id, code, name, kind, category, url_template, attribution,
                       min_zoom, max_zoom, enabled, is_default
                FROM gis.base_tile_sources
                WHERE code = :code
                """,
                Map.of("code", code),
                ROW_MAPPER
        );
        return rows.stream().findFirst();
    }

    public Optional<BaseTileSourceDto> findDefaultByKind(TileSourceKind kind) {
        List<BaseTileSourceDto> rows = jdbc.query(
                """
                SELECT id, code, name, kind, category, url_template, attribution,
                       min_zoom, max_zoom, enabled, is_default
                FROM gis.base_tile_sources
                WHERE kind = :kind AND enabled = TRUE
                ORDER BY is_default DESC, created_at ASC
                LIMIT 1
                """,
                Map.of("kind", kind.name()),
                ROW_MAPPER
        );
        return rows.stream().findFirst();
    }

    public boolean existsByCode(String code) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM gis.base_tile_sources WHERE code = :code",
                Map.of("code", code),
                Integer.class
        );
        return count != null && count > 0;
    }

    public BaseTileSourceDto insert(BaseTileSourceDto dto) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", dto.id())
                .addValue("code", dto.code())
                .addValue("name", dto.name())
                .addValue("kind", dto.kind().name())
                .addValue("category", dto.category().name())
                .addValue("urlTemplate", dto.urlTemplate())
                .addValue("attribution", dto.attribution())
                .addValue("minZoom", dto.minZoom())
                .addValue("maxZoom", dto.maxZoom())
                .addValue("enabled", dto.enabled())
                .addValue("isDefault", dto.defaultSource());
        jdbc.update(
                """
                INSERT INTO gis.base_tile_sources (
                    id, code, name, kind, category, url_template, attribution,
                    min_zoom, max_zoom, enabled, is_default
                ) VALUES (
                    :id, :code, :name, :kind, :category, :urlTemplate, :attribution,
                    :minZoom, :maxZoom, :enabled, :isDefault
                )
                """,
                params
        );
        return dto;
    }

    public BaseTileSourceDto update(BaseTileSourceDto dto) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", dto.id())
                .addValue("code", dto.code())
                .addValue("name", dto.name())
                .addValue("kind", dto.kind().name())
                .addValue("category", dto.category().name())
                .addValue("urlTemplate", dto.urlTemplate())
                .addValue("attribution", dto.attribution())
                .addValue("minZoom", dto.minZoom())
                .addValue("maxZoom", dto.maxZoom())
                .addValue("enabled", dto.enabled())
                .addValue("isDefault", dto.defaultSource());
        jdbc.update(
                """
                UPDATE gis.base_tile_sources
                SET code = :code,
                    name = :name,
                    kind = :kind,
                    category = :category,
                    url_template = :urlTemplate,
                    attribution = :attribution,
                    min_zoom = :minZoom,
                    max_zoom = :maxZoom,
                    enabled = :enabled,
                    is_default = :isDefault
                WHERE id = :id
                """,
                params
        );
        return dto;
    }

    public void clearDefaultForKind(TileSourceKind kind, UUID exceptId) {
        jdbc.update(
                """
                UPDATE gis.base_tile_sources
                SET is_default = FALSE
                WHERE kind = :kind AND id <> :exceptId AND is_default = TRUE
                """,
                Map.of("kind", kind.name(), "exceptId", exceptId)
        );
    }

    public int deleteById(UUID id) {
        return jdbc.update("DELETE FROM gis.base_tile_sources WHERE id = :id", Map.of("id", id));
    }
}
