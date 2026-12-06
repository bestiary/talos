package ua.talos.gis.internal.persistence;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ua.talos.gis.api.MapScalePreset;
import ua.talos.gis.api.MapStatus;
import ua.talos.gis.api.TerrainMapDto;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class TerrainMapRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public TerrainMapRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    private RowMapper<TerrainMapDto> rowMapper() {
        return (rs, rowNum) -> {
            Timestamp createdTs = rs.getTimestamp("created_at");
            Timestamp updatedTs = rs.getTimestamp("updated_at");
            return new TerrainMapDto(
                    rs.getObject("id", UUID.class),
                    rs.getString("name"),
                    rs.getString("description"),
                    MapScalePreset.valueOf(rs.getString("scale_preset")),
                    rs.getDouble("min_lon"),
                    rs.getDouble("min_lat"),
                    rs.getDouble("max_lon"),
                    rs.getDouble("max_lat"),
                    rs.getDouble("center_lon"),
                    rs.getDouble("center_lat"),
                    rs.getInt("utm_srid"),
                    rs.getDouble("width_m"),
                    rs.getDouble("height_m"),
                    rs.getInt("dem_grid_cols"),
                    rs.getInt("dem_grid_rows"),
                    rs.getDouble("dem_resolution_m"),
                    rs.getDouble("min_elevation_m"),
                    rs.getDouble("max_elevation_m"),
                    readJsonMap(rs.getString("lod_manifest_jsonb")),
                    MapStatus.valueOf(rs.getString("status")),
                    rs.getInt("progress_pct"),
                    rs.getString("status_message"),
                    rs.getLong("object_count"),
                    rs.getLong("patch_count"),
                    rs.getString("created_by"),
                    createdTs != null ? createdTs.toInstant() : Instant.now(),
                    updatedTs != null ? updatedTs.toInstant() : Instant.now()
            );
        };
    }

    public long count() {
        Long cnt = jdbc.queryForObject("SELECT COUNT(*) FROM gis.terrain_maps", Map.of(), Long.class);
        return cnt != null ? cnt : 0L;
    }

    public List<TerrainMapDto> findAll() {
        return jdbc.query(
                """
                SELECT m.id, m.name, m.description, m.scale_preset,
                       m.min_lon, m.min_lat, m.max_lon, m.max_lat,
                       m.center_lon, m.center_lat, m.utm_srid,
                       m.width_m, m.height_m,
                       m.dem_grid_cols, m.dem_grid_rows, m.dem_resolution_m,
                       m.min_elevation_m, m.max_elevation_m,
                       m.lod_manifest_jsonb::text AS lod_manifest_jsonb,
                       m.status, m.progress_pct, m.status_message,
                       m.created_by, m.created_at, m.updated_at,
                       (SELECT COUNT(*) FROM gis.map_objects o WHERE o.map_id = m.id) AS object_count,
                       (SELECT COUNT(*) FROM gis.map_surface_patches p WHERE p.map_id = m.id) AS patch_count
                FROM gis.terrain_maps m
                ORDER BY m.created_at DESC
                """,
                rowMapper()
        );
    }

    public Optional<TerrainMapDto> findById(UUID id) {
        List<TerrainMapDto> rows = jdbc.query(
                """
                SELECT m.id, m.name, m.description, m.scale_preset,
                       m.min_lon, m.min_lat, m.max_lon, m.max_lat,
                       m.center_lon, m.center_lat, m.utm_srid,
                       m.width_m, m.height_m,
                       m.dem_grid_cols, m.dem_grid_rows, m.dem_resolution_m,
                       m.min_elevation_m, m.max_elevation_m,
                       m.lod_manifest_jsonb::text AS lod_manifest_jsonb,
                       m.status, m.progress_pct, m.status_message,
                       m.created_by, m.created_at, m.updated_at,
                       (SELECT COUNT(*) FROM gis.map_objects o WHERE o.map_id = m.id) AS object_count,
                       (SELECT COUNT(*) FROM gis.map_surface_patches p WHERE p.map_id = m.id) AS patch_count
                FROM gis.terrain_maps m
                WHERE m.id = :id
                """,
                Map.of("id", id),
                rowMapper()
        );
        return rows.stream().findFirst();
    }

    public boolean existsById(UUID id) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM gis.terrain_maps WHERE id = :id",
                Map.of("id", id),
                Integer.class
        );
        return count != null && count > 0;
    }

    public void insert(
            UUID id,
            String name,
            String description,
            MapScalePreset scalePreset,
            double minLon,
            double minLat,
            double maxLon,
            double maxLat,
            double centerLon,
            double centerLat,
            int utmSrid,
            double widthM,
            double heightM,
            int demGridCols,
            int demGridRows,
            double demResolutionM,
            double minElevationM,
            double maxElevationM,
            Map<String, Object> lodManifest,
            String storagePath,
            MapStatus status,
            int progressPct,
            String statusMessage,
            String createdBy,
            Instant now
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("name", name)
                .addValue("description", description)
                .addValue("scalePreset", scalePreset.name())
                .addValue("minLon", minLon)
                .addValue("minLat", minLat)
                .addValue("maxLon", maxLon)
                .addValue("maxLat", maxLat)
                .addValue("centerLon", centerLon)
                .addValue("centerLat", centerLat)
                .addValue("utmSrid", utmSrid)
                .addValue("widthM", widthM)
                .addValue("heightM", heightM)
                .addValue("demGridCols", demGridCols)
                .addValue("demGridRows", demGridRows)
                .addValue("demResolutionM", demResolutionM)
                .addValue("minElevationM", minElevationM)
                .addValue("maxElevationM", maxElevationM)
                .addValue("lodManifest", writeJson(lodManifest))
                .addValue("storagePath", storagePath)
                .addValue("status", status.name())
                .addValue("progressPct", progressPct)
                .addValue("statusMessage", statusMessage)
                .addValue("createdBy", createdBy)
                .addValue("now", Timestamp.from(now));

        jdbc.update(
                """
                INSERT INTO gis.terrain_maps (
                    id, name, description, scale_preset, bbox,
                    min_lon, min_lat, max_lon, max_lat,
                    center_lon, center_lat, utm_srid,
                    width_m, height_m,
                    dem_grid_cols, dem_grid_rows, dem_resolution_m,
                    min_elevation_m, max_elevation_m,
                    lod_manifest_jsonb, storage_path,
                    status, progress_pct, status_message,
                    created_by, created_at, updated_at
                ) VALUES (
                    :id, :name, :description, :scalePreset,
                    public.ST_SetSRID(public.ST_MakeEnvelope(:minLon, :minLat, :maxLon, :maxLat, 4326), 4326),
                    :minLon, :minLat, :maxLon, :maxLat,
                    :centerLon, :centerLat, :utmSrid,
                    :widthM, :heightM,
                    :demGridCols, :demGridRows, :demResolutionM,
                    :minElevationM, :maxElevationM,
                    CAST(:lodManifest AS jsonb), :storagePath,
                    :status, :progressPct, :statusMessage,
                    :createdBy, :now, :now
                )
                """,
                params
        );
    }

    public void updateProgress(UUID id, MapStatus status, int progressPct, String statusMessage) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("status", status.name())
                .addValue("progressPct", progressPct)
                .addValue("statusMessage", statusMessage)
                .addValue("now", Timestamp.from(Instant.now()));
        jdbc.update(
                """
                UPDATE gis.terrain_maps
                SET status = :status,
                    progress_pct = :progressPct,
                    status_message = :statusMessage,
                    updated_at = :now
                WHERE id = :id
                """,
                params
        );
    }

    public void updateDemMetadata(
            UUID id,
            int demGridCols,
            int demGridRows,
            double demResolutionM,
            double minElevationM,
            double maxElevationM,
            Map<String, Object> lodManifest
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("demGridCols", demGridCols)
                .addValue("demGridRows", demGridRows)
                .addValue("demResolutionM", demResolutionM)
                .addValue("minElevationM", minElevationM)
                .addValue("maxElevationM", maxElevationM)
                .addValue("lodManifest", writeJson(lodManifest))
                .addValue("now", Timestamp.from(Instant.now()));
        jdbc.update(
                """
                UPDATE gis.terrain_maps
                SET dem_grid_cols = :demGridCols,
                    dem_grid_rows = :demGridRows,
                    dem_resolution_m = :demResolutionM,
                    min_elevation_m = :minElevationM,
                    max_elevation_m = :maxElevationM,
                    lod_manifest_jsonb = CAST(:lodManifest AS jsonb),
                    updated_at = :now
                WHERE id = :id
                """,
                params
        );
    }

    public void updateMetadata(UUID id, String name, String description) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("name", name)
                .addValue("description", description)
                .addValue("now", Timestamp.from(Instant.now()));
        jdbc.update(
                """
                UPDATE gis.terrain_maps
                SET name = :name,
                    description = :description,
                    updated_at = :now
                WHERE id = :id
                """,
                params
        );
    }

    public int deleteById(UUID id) {
        return jdbc.update("DELETE FROM gis.terrain_maps WHERE id = :id", Map.of("id", id));
    }

    private String writeJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map == null ? Map.of() : map);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private Map<String, Object> readJsonMap(String raw) {
        if (raw == null || raw.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(raw, MAP_TYPE);
        } catch (Exception ex) {
            return Map.of();
        }
    }
}
