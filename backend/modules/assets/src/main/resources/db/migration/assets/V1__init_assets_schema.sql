-- 3D Assets, Texture Packs & Material Presets schema (isolated inside schema: assets)

CREATE TABLE model_assets (
    id UUID PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    category VARCHAR(32) NOT NULL DEFAULT 'OTHER',
    damage_state VARCHAR(16) NOT NULL DEFAULT 'INTACT',
    glb_path VARCHAR(512) NOT NULL,
    original_filename VARCHAR(256) NOT NULL,
    file_size_bytes BIGINT NOT NULL DEFAULT 0,
    sha256 VARCHAR(64) NOT NULL,
    polygon_count INT NOT NULL DEFAULT 0,
    mesh_count INT NOT NULL DEFAULT 0,
    material_slots_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    node_names_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    thumbnail_path VARCHAR(512) NULL,
    scale DOUBLE PRECISION NOT NULL DEFAULT 1.0,
    rotation_offset_deg DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    pivot_y DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    node_mapping_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    hitbox_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    intact_asset_id UUID NULL REFERENCES model_assets(id) ON DELETE SET NULL,
    damaged_asset_id UUID NULL REFERENCES model_assets(id) ON DELETE SET NULL,
    destroyed_asset_id UUID NULL REFERENCES model_assets(id) ON DELETE SET NULL,
    tags_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_assets_models_category ON model_assets(category);
CREATE INDEX idx_assets_models_damage_state ON model_assets(damage_state);
CREATE INDEX idx_assets_models_name ON model_assets(name);

CREATE TABLE texture_packs (
    id UUID PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(512) NULL,
    category VARCHAR(32) NOT NULL DEFAULT 'CAMO',
    albedo_path VARCHAR(512) NULL,
    normal_path VARCHAR(512) NULL,
    roughness_metalness_path VARCHAR(512) NULL,
    thermal_path VARCHAR(512) NULL,
    base_color_hex VARCHAR(16) NOT NULL DEFAULT '#6b7280',
    roughness_factor DOUBLE PRECISION NOT NULL DEFAULT 0.75,
    metalness_factor DOUBLE PRECISION NOT NULL DEFAULT 0.15,
    thermal_heat_level DOUBLE PRECISION NOT NULL DEFAULT 0.35,
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_assets_textures_category ON texture_packs(category);
CREATE INDEX idx_assets_textures_name ON texture_packs(name);

CREATE TABLE material_presets (
    id UUID PRIMARY KEY,
    model_id UUID NOT NULL REFERENCES model_assets(id) ON DELETE CASCADE,
    name VARCHAR(160) NOT NULL,
    slot_overrides_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_assets_presets_model ON material_presets(model_id);
