package ua.talos.gis.internal.persistence;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ua.talos.gis.api.MapSurfacePatchDto;
import ua.talos.gis.api.SurfaceType;
import ua.talos.gis.internal.service.GeoMath;
import ua.talos.shared.api.ValidationException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MapSurfacePatchRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public MapSurfacePatchRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    private RowMapper<MapSurfacePatchDto> rowMapper() {
        return (rs, rowNum) -> {
            Timestamp createdTs = rs.getTimestamp("created_at");
            Timestamp updatedTs = rs.getTimestamp("updated_at");
            return new MapSurfacePatchDto(
                    rs.getObject("id", UUID.class),
                    rs.getObject("map_id", UUID.class),
                    rs.getString("name"),
                    SurfaceType.valueOf(rs.getString("surface_type")),
                    readJsonMap(rs.getString("geojson")),
                    readJsonMap(rs.getString("props_jsonb")),
                    createdTs != null ? createdTs.toInstant() : Instant.now(),
                    updatedTs != null ? updatedTs.toInstant() : Instant.now()
            );
        };
    }

    public List<MapSurfacePatchDto> findByMapId(UUID mapId) {
        return jdbc.query(
                """
                SELECT id, map_id, name, surface_type,
                       geojson::text AS geojson,
                       props_jsonb::text AS props_jsonb,
                       created_at, updated_at
                FROM gis.map_surface_patches
                WHERE map_id = :mapId
                ORDER BY created_at ASC, id ASC
                """,
                Map.of("mapId", mapId),
                rowMapper()
        );
    }

    public Optional<MapSurfacePatchDto> findByIdAndMapId(UUID id, UUID mapId) {
        List<MapSurfacePatchDto> rows = jdbc.query(
                """
                SELECT id, map_id, name, surface_type,
                       geojson::text AS geojson,
                       props_jsonb::text AS props_jsonb,
                       created_at, updated_at
                FROM gis.map_surface_patches
                WHERE id = :id AND map_id = :mapId
                """,
                Map.of("id", id, "mapId", mapId),
                rowMapper()
        );
        return rows.stream().findFirst();
    }

    /**
     * Queries all surface types intersecting the given point (with a tiny ~12m buffer for linear features
     * such as ROAD, KSS, and BORDER_LINE).
     */
    public List<SurfaceType> findSurfaceTypesAtPoint(UUID mapId, double lon, double lat) {
        return jdbc.query(
                """
                SELECT surface_type
                FROM gis.map_surface_patches
                WHERE map_id = :mapId
                  AND (
                    public.ST_Intersects(geom, public.ST_SetSRID(public.ST_MakePoint(:lon, :lat), 4326))
                    OR (
                        public.ST_Dimension(geom) < 2
                        AND public.ST_DWithin(geom, public.ST_SetSRID(public.ST_MakePoint(:lon, :lat), 4326), 0.00012)
                    )
                  )
                """,
                Map.of("mapId", mapId, "lon", lon, "lat", lat),
                (rs, rowNum) -> SurfaceType.valueOf(rs.getString("surface_type"))
        );
    }

    public MapSurfacePatchDto insert(MapSurfacePatchDto dto) {
        Map<String, Object> geomOnly = GeoMath.extractGeometryMap(dto.geojson());
        if (geomOnly == null) {
            throw new ValidationException("INVALID_GEOJSON", "Surface patch requires a valid GeoJSON Geometry or Feature");
        }
        String geomJson = writeJson(geomOnly);
        String fullGeoJson = writeJson(dto.geojson());

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", dto.id())
                .addValue("mapId", dto.mapId())
                .addValue("name", dto.name())
                .addValue("surfaceType", dto.surfaceType().name())
                .addValue("geomJson", geomJson)
                .addValue("geojson", fullGeoJson)
                .addValue("props", writeJson(dto.props()))
                .addValue("createdAt", Timestamp.from(dto.createdAt()))
                .addValue("updatedAt", Timestamp.from(dto.updatedAt()));

        jdbc.update(
                """
                INSERT INTO gis.map_surface_patches (
                    id, map_id, name, surface_type, geom, geojson, props_jsonb, created_at, updated_at
                ) VALUES (
                    :id, :mapId, :name, :surfaceType,
                    public.ST_SetSRID(public.ST_GeomFromGeoJSON(:geomJson), 4326),
                    CAST(:geojson AS jsonb),
                    CAST(:props AS jsonb),
                    :createdAt, :updatedAt
                )
                """,
                params
        );
        return dto;
    }

    /**
     * Inserts a surface patch after validating, clipping it to the map bounding box,
     * and simplifying very dense geometries (>450 vertices) in PostGIS.
     * Returns true if a non-empty clipped geometry was inserted.
     */
    public boolean insertClipped(
            MapSurfacePatchDto dto,
            double minLon, double minLat, double maxLon, double maxLat
    ) {
        Map<String, Object> geomOnly = GeoMath.extractGeometryMap(dto.geojson());
        if (geomOnly == null) {
            return false;
        }
        String geomJson = writeJson(geomOnly);

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", dto.id())
                .addValue("mapId", dto.mapId())
                .addValue("name", dto.name())
                .addValue("surfaceType", dto.surfaceType().name())
                .addValue("geomJson", geomJson)
                .addValue("props", writeJson(dto.props()))
                .addValue("minLon", minLon)
                .addValue("minLat", minLat)
                .addValue("maxLon", maxLon)
                .addValue("maxLat", maxLat)
                .addValue("createdAt", Timestamp.from(dto.createdAt()))
                .addValue("updatedAt", Timestamp.from(dto.updatedAt()));

        int rows = jdbc.update(
                """
                WITH raw_geom AS (
                    SELECT public.ST_MakeValid(public.ST_SetSRID(public.ST_GeomFromGeoJSON(:geomJson), 4326)) AS g
                ),
                clipped AS (
                    SELECT public.ST_Intersection(
                               g,
                               public.ST_MakeEnvelope(:minLon, :minLat, :maxLon, :maxLat, 4326)
                           ) AS g,
                           public.ST_Dimension(g) AS orig_dim
                    FROM raw_geom
                ),
                typed AS (
                    SELECT CASE
                               WHEN orig_dim = 2 THEN public.ST_CollectionExtract(g, 3)
                               WHEN orig_dim = 1 THEN public.ST_CollectionExtract(g, 2)
                               ELSE g
                           END AS g
                    FROM clipped
                ),
                simplified AS (
                    SELECT CASE
                               WHEN g IS NULL OR public.ST_IsEmpty(g) THEN NULL
                               WHEN public.ST_NPoints(g) > 450 THEN public.ST_SimplifyPreserveTopology(g, 0.00004)
                               ELSE g
                           END AS g
                    FROM typed
                )
                INSERT INTO gis.map_surface_patches (
                    id, map_id, name, surface_type, geom, geojson, props_jsonb, created_at, updated_at
                )
                SELECT :id, :mapId, :name, :surfaceType,
                       g,
                       CAST(public.ST_AsGeoJSON(g, 6) AS jsonb),
                       CAST(:props AS jsonb),
                       :createdAt, :updatedAt
                FROM simplified
                WHERE g IS NOT NULL AND NOT public.ST_IsEmpty(g)
                """,
                params
        );
        return rows > 0;
    }

    public int deleteByIdAndMapId(UUID id, UUID mapId) {
        return jdbc.update(
                "DELETE FROM gis.map_surface_patches WHERE id = :id AND map_id = :mapId",
                Map.of("id", id, "mapId", mapId)
        );
    }

    public int deleteOsmPatchesByMapId(UUID mapId) {
        return jdbc.update(
                "DELETE FROM gis.map_surface_patches WHERE map_id = :mapId AND props_jsonb ->> 'osmId' IS NOT NULL",
                Map.of("mapId", mapId)
        );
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
