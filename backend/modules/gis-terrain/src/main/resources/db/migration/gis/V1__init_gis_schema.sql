-- TALOS Phase 4: Isolated PostGIS schema `gis`

CREATE TABLE base_tile_sources (
    id           UUID PRIMARY KEY,
    code         VARCHAR(64)  NOT NULL UNIQUE,
    name         VARCHAR(160) NOT NULL,
    kind         VARCHAR(32)  NOT NULL,
    category     VARCHAR(32)  NOT NULL,
    url_template VARCHAR(512) NOT NULL,
    attribution  VARCHAR(256) NOT NULL DEFAULT '',
    min_zoom     INT          NOT NULL DEFAULT 0,
    max_zoom     INT          NOT NULL DEFAULT 18,
    enabled      BOOLEAN      NOT NULL DEFAULT TRUE,
    is_default   BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE terrain_maps (
    id                 UUID PRIMARY KEY,
    name               VARCHAR(160)                 NOT NULL,
    description        VARCHAR(512),
    scale_preset       VARCHAR(32)                  NOT NULL,
    bbox               public.geometry(Polygon, 4326) NOT NULL,
    min_lon            DOUBLE PRECISION             NOT NULL,
    min_lat            DOUBLE PRECISION             NOT NULL,
    max_lon            DOUBLE PRECISION             NOT NULL,
    max_lat            DOUBLE PRECISION             NOT NULL,
    center_lon         DOUBLE PRECISION             NOT NULL,
    center_lat         DOUBLE PRECISION             NOT NULL,
    utm_srid           INT                          NOT NULL,
    width_m            DOUBLE PRECISION             NOT NULL,
    height_m           DOUBLE PRECISION             NOT NULL,
    dem_grid_cols      INT                          NOT NULL,
    dem_grid_rows      INT                          NOT NULL,
    dem_resolution_m   DOUBLE PRECISION             NOT NULL,
    min_elevation_m    DOUBLE PRECISION             NOT NULL,
    max_elevation_m    DOUBLE PRECISION             NOT NULL,
    lod_manifest_jsonb JSONB                        NOT NULL DEFAULT '{}'::jsonb,
    storage_path       VARCHAR(512)                 NOT NULL,
    status             VARCHAR(32)                  NOT NULL DEFAULT 'READY',
    progress_pct       INT                          NOT NULL DEFAULT 100,
    status_message     VARCHAR(512),
    created_by         VARCHAR(64)                  NOT NULL DEFAULT 'system',
    created_at         TIMESTAMPTZ                  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ                  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_terrain_maps_bbox ON terrain_maps USING GIST (bbox);

CREATE TABLE map_objects (
    id                   UUID PRIMARY KEY,
    map_id               UUID                         NOT NULL REFERENCES terrain_maps(id) ON DELETE CASCADE,
    template_id          UUID                         NOT NULL,
    name                 VARCHAR(160)                 NOT NULL,
    source               VARCHAR(24)                  NOT NULL DEFAULT 'MANUAL',
    osm_id               BIGINT                       NULL,
    geom                 public.geometry(PointZ, 4326) NOT NULL,
    lon                  DOUBLE PRECISION             NOT NULL,
    lat                  DOUBLE PRECISION             NOT NULL,
    elevation_m          DOUBLE PRECISION             NOT NULL DEFAULT 0,
    rotation_deg         DOUBLE PRECISION             NOT NULL DEFAULT 0,
    scale                DOUBLE PRECISION             NOT NULL DEFAULT 1.0,
    override_asset_id    UUID                         NULL,
    override_material_id UUID                         NULL,
    override_sidc        VARCHAR(20)                  NULL,
    override_props_jsonb JSONB                        NOT NULL DEFAULT '{}'::jsonb,
    footprint_geojson    JSONB                        NULL,
    created_at           TIMESTAMPTZ                  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ                  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_map_objects_geom ON map_objects USING GIST (geom);
CREATE INDEX idx_map_objects_map_id ON map_objects (map_id);

CREATE TABLE map_surface_patches (
    id           UUID PRIMARY KEY,
    map_id       UUID                           NOT NULL REFERENCES terrain_maps(id) ON DELETE CASCADE,
    name         VARCHAR(160)                   NOT NULL,
    surface_type VARCHAR(32)                    NOT NULL,
    geom         public.geometry(Geometry, 4326) NOT NULL,
    geojson      JSONB                          NOT NULL,
    props_jsonb  JSONB                          NOT NULL DEFAULT '{}'::jsonb,
    created_at   TIMESTAMPTZ                    NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ                    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_map_surface_patches_geom ON map_surface_patches USING GIST (geom);
CREATE INDEX idx_map_surface_patches_map_id ON map_surface_patches (map_id);
