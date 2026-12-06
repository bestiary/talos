package ua.talos.gis.internal.persistence;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ua.talos.gis.api.MapObjectDto;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MapObjectRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public MapObjectRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    private RowMapper<MapObjectDto> rowMapper() {
        return (rs, rowNum) -> {
            Long osmId = rs.getObject("osm_id") != null ? rs.getLong("osm_id") : null;
            Timestamp createdTs = rs.getTimestamp("created_at");
            Timestamp updatedTs = rs.getTimestamp("updated_at");
            String footprintStr = rs.getString("footprint_geojson");
            return new MapObjectDto(
                    rs.getObject("id", UUID.class),
                    rs.getObject("map_id", UUID.class),
                    rs.getObject("template_id", UUID.class),
                    rs.getString("name"),
                    rs.getString("source"),
                    osmId,
                    rs.getDouble("lon"),
                    rs.getDouble("lat"),
                    rs.getDouble("elevation_m"),
                    rs.getDouble("rotation_deg"),
                    rs.getDouble("scale"),
                    rs.getObject("override_asset_id", UUID.class),
                    rs.getObject("override_material_id", UUID.class),
                    rs.getString("override_sidc"),
                    readJsonMap(rs.getString("override_props_jsonb")),
                    footprintStr != null ? readJsonMap(footprintStr) : null,
                    createdTs != null ? createdTs.toInstant() : Instant.now(),
                    updatedTs != null ? updatedTs.toInstant() : Instant.now()
            );
        };
    }

    public List<MapObjectDto> findByMapId(UUID mapId) {
        return jdbc.query(
                """
                SELECT id, map_id, template_id, name, source, osm_id,
                       lon, lat, elevation_m, rotation_deg, scale,
                       override_asset_id, override_material_id, override_sidc,
                       override_props_jsonb::text AS override_props_jsonb,
                       footprint_geojson::text AS footprint_geojson,
                       created_at, updated_at
                FROM gis.map_objects
                WHERE map_id = :mapId
                ORDER BY created_at ASC, id ASC
                """,
                Map.of("mapId", mapId),
                rowMapper()
        );
    }

    public Optional<MapObjectDto> findByIdAndMapId(UUID id, UUID mapId) {
        List<MapObjectDto> rows = jdbc.query(
                """
                SELECT id, map_id, template_id, name, source, osm_id,
                       lon, lat, elevation_m, rotation_deg, scale,
                       override_asset_id, override_material_id, override_sidc,
                       override_props_jsonb::text AS override_props_jsonb,
                       footprint_geojson::text AS footprint_geojson,
                       created_at, updated_at
                FROM gis.map_objects
                WHERE id = :id AND map_id = :mapId
                """,
                Map.of("id", id, "mapId", mapId),
                rowMapper()
        );
        return rows.stream().findFirst();
    }

    public MapObjectDto insert(MapObjectDto dto) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", dto.id())
                .addValue("mapId", dto.mapId())
                .addValue("templateId", dto.templateId())
                .addValue("name", dto.name())
                .addValue("source", dto.source())
                .addValue("osmId", dto.osmId(), Types.BIGINT)
                .addValue("lon", dto.lon())
                .addValue("lat", dto.lat())
                .addValue("elevationM", dto.elevationM())
                .addValue("rotationDeg", dto.rotationDeg())
                .addValue("scale", dto.scale())
                .addValue("overrideAssetId", dto.overrideAssetId() != null ? dto.overrideAssetId().toString() : null, Types.VARCHAR)
                .addValue("overrideMaterialId", dto.overrideMaterialId() != null ? dto.overrideMaterialId().toString() : null, Types.VARCHAR)
                .addValue("overrideSidc", dto.overrideSidc(), Types.VARCHAR)
                .addValue("overrideProps", writeJson(dto.overrideProps()))
                .addValue("footprintGeojson", dto.footprintGeojson() != null ? writeJson(dto.footprintGeojson()) : null, Types.VARCHAR)
                .addValue("createdAt", Timestamp.from(dto.createdAt()))
                .addValue("updatedAt", Timestamp.from(dto.updatedAt()));

        jdbc.update(
                """
                INSERT INTO gis.map_objects (
                    id, map_id, template_id, name, source, osm_id,
                    geom, lon, lat, elevation_m, rotation_deg, scale,
                    override_asset_id, override_material_id, override_sidc,
                    override_props_jsonb, footprint_geojson,
                    created_at, updated_at
                ) VALUES (
                    :id, :mapId, :templateId, :name, :source, :osmId,
                    public.ST_SetSRID(public.ST_MakePoint(:lon, :lat, :elevationM), 4326),
                    :lon, :lat, :elevationM, :rotationDeg, :scale,
                    CAST(:overrideAssetId AS uuid), CAST(:overrideMaterialId AS uuid), :overrideSidc,
                    CAST(:overrideProps AS jsonb), CAST(:footprintGeojson AS jsonb),
                    :createdAt, :updatedAt
                )
                """,
                params
        );
        return dto;
    }

    public MapObjectDto update(MapObjectDto dto) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", dto.id())
                .addValue("mapId", dto.mapId())
                .addValue("templateId", dto.templateId())
                .addValue("name", dto.name())
                .addValue("lon", dto.lon())
                .addValue("lat", dto.lat())
                .addValue("elevationM", dto.elevationM())
                .addValue("rotationDeg", dto.rotationDeg())
                .addValue("scale", dto.scale())
                .addValue("overrideAssetId", dto.overrideAssetId() != null ? dto.overrideAssetId().toString() : null, Types.VARCHAR)
                .addValue("overrideMaterialId", dto.overrideMaterialId() != null ? dto.overrideMaterialId().toString() : null, Types.VARCHAR)
                .addValue("overrideSidc", dto.overrideSidc(), Types.VARCHAR)
                .addValue("overrideProps", writeJson(dto.overrideProps()))
                .addValue("footprintGeojson", dto.footprintGeojson() != null ? writeJson(dto.footprintGeojson()) : null, Types.VARCHAR)
                .addValue("updatedAt", Timestamp.from(dto.updatedAt()));

        jdbc.update(
                """
                UPDATE gis.map_objects
                SET template_id = :templateId,
                    name = :name,
                    geom = public.ST_SetSRID(public.ST_MakePoint(:lon, :lat, :elevationM), 4326),
                    lon = :lon,
                    lat = :lat,
                    elevation_m = :elevationM,
                    rotation_deg = :rotationDeg,
                    scale = :scale,
                    override_asset_id = CAST(:overrideAssetId AS uuid),
                    override_material_id = CAST(:overrideMaterialId AS uuid),
                    override_sidc = :overrideSidc,
                    override_props_jsonb = CAST(:overrideProps AS jsonb),
                    footprint_geojson = CAST(:footprintGeojson AS jsonb),
                    updated_at = :updatedAt
                WHERE id = :id AND map_id = :mapId
                """,
                params
        );
        return dto;
    }

    public int deleteByIdAndMapId(UUID id, UUID mapId) {
        return jdbc.update(
                "DELETE FROM gis.map_objects WHERE id = :id AND map_id = :mapId",
                Map.of("id", id, "mapId", mapId)
        );
    }

    public int deleteByMapIdAndSource(UUID mapId, String source) {
        return jdbc.update(
                "DELETE FROM gis.map_objects WHERE map_id = :mapId AND source = :source",
                Map.of("mapId", mapId, "source", source)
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
