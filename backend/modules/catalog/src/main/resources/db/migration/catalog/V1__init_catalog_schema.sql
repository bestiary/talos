-- Data-Driven Tactical Catalog schema (isolated inside schema: catalog)
-- NO cross-schema SQL foreign keys; cross-module links to assets/symbology are validated via public Java APIs.

CREATE TABLE ammo_defs (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(512) NULL,
    caliber_mm DOUBLE PRECISION NOT NULL DEFAULT 0,
    ammo_type VARCHAR(32) NOT NULL,
    muzzle_velocity_ms DOUBLE PRECISION NOT NULL DEFAULT 0,
    weight_kg DOUBLE PRECISION NOT NULL DEFAULT 0,
    penetration_curve_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    blast_radius_m DOUBLE PRECISION NOT NULL DEFAULT 0,
    frag_radius_m DOUBLE PRECISION NOT NULL DEFAULT 0,
    smoke_duration_sec DOUBLE PRECISION NOT NULL DEFAULT 0,
    smoke_radius_m DOUBLE PRECISION NOT NULL DEFAULT 0,
    damage_hp DOUBLE PRECISION NOT NULL DEFAULT 10,
    non_lethal BOOLEAN NOT NULL DEFAULT FALSE,
    tags_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_catalog_ammo_type ON ammo_defs(ammo_type);
CREATE INDEX idx_catalog_ammo_name ON ammo_defs(name);

CREATE TABLE weapon_defs (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(512) NULL,
    category VARCHAR(32) NOT NULL,
    guidance_type VARCHAR(32) NOT NULL,
    compatible_ammo_ids_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    min_range_m DOUBLE PRECISION NOT NULL DEFAULT 0,
    effective_range_m DOUBLE PRECISION NOT NULL DEFAULT 300,
    max_range_m DOUBLE PRECISION NOT NULL DEFAULT 600,
    rate_of_fire_rpm DOUBLE PRECISION NOT NULL DEFAULT 60,
    burst_size INT NOT NULL DEFAULT 1,
    reload_time_sec DOUBLE PRECISION NOT NULL DEFAULT 3,
    cep_m DOUBLE PRECISION NOT NULL DEFAULT 1,
    stabilized BOOLEAN NOT NULL DEFAULT FALSE,
    indirect_fire BOOLEAN NOT NULL DEFAULT FALSE,
    projectile_flight_speed_ms DOUBLE PRECISION NOT NULL DEFAULT 700,
    tags_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_catalog_weapon_category ON weapon_defs(category);
CREATE INDEX idx_catalog_weapon_name ON weapon_defs(name);

CREATE TABLE sensor_defs (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(512) NULL,
    sensor_type VARCHAR(32) NOT NULL,
    detection_range_m DOUBLE PRECISION NOT NULL DEFAULT 1000,
    recognition_range_m DOUBLE PRECISION NOT NULL DEFAULT 600,
    identification_range_m DOUBLE PRECISION NOT NULL DEFAULT 300,
    fov_deg DOUBLE PRECISION NOT NULL DEFAULT 120,
    night_effectiveness DOUBLE PRECISION NOT NULL DEFAULT 0.2,
    foliage_penetration DOUBLE PRECISION NOT NULL DEFAULT 0.2,
    smoke_weather_penetration DOUBLE PRECISION NOT NULL DEFAULT 0.2,
    detects_footprints BOOLEAN NOT NULL DEFAULT FALSE,
    passive BOOLEAN NOT NULL DEFAULT TRUE,
    requires_los BOOLEAN NOT NULL DEFAULT TRUE,
    tags_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_catalog_sensor_type ON sensor_defs(sensor_type);
CREATE INDEX idx_catalog_sensor_name ON sensor_defs(name);

CREATE TABLE comms_defs (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(512) NULL,
    frequency_band VARCHAR(64) NOT NULL DEFAULT 'VHF',
    power_watts DOUBLE PRECISION NOT NULL DEFAULT 5,
    max_range_km DOUBLE PRECISION NOT NULL DEFAULT 5,
    ew_resistance DOUBLE PRECISION NOT NULL DEFAULT 0.5,
    encrypted BOOLEAN NOT NULL DEFAULT TRUE,
    can_relay BOOLEAN NOT NULL DEFAULT FALSE,
    uav_relay_capable BOOLEAN NOT NULL DEFAULT FALSE,
    tags_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_catalog_comms_name ON comms_defs(name);

CREATE TABLE ew_defs (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(512) NULL,
    pattern VARCHAR(32) NOT NULL,
    radius_m DOUBLE PRECISION NOT NULL DEFAULT 500,
    sector_angle_deg DOUBLE PRECISION NOT NULL DEFAULT 360,
    jamming_power DOUBLE PRECISION NOT NULL DEFAULT 0.7,
    suppresses_uav BOOLEAN NOT NULL DEFAULT TRUE,
    suppresses_fpv BOOLEAN NOT NULL DEFAULT TRUE,
    suppresses_gnss BOOLEAN NOT NULL DEFAULT FALSE,
    suppresses_vhf_uhf BOOLEAN NOT NULL DEFAULT FALSE,
    tags_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_catalog_ew_pattern ON ew_defs(pattern);
CREATE INDEX idx_catalog_ew_name ON ew_defs(name);

CREATE TABLE unit_templates (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(512) NULL,
    category VARCHAR(32) NOT NULL,
    sidc_20 VARCHAR(20) NOT NULL,
    default_amplifiers_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    default_asset_id UUID NULL,
    default_material_id UUID NULL,
    armor_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    mobility_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    equipment_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    capabilities_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    optical_signature DOUBLE PRECISION NOT NULL DEFAULT 0.6,
    thermal_signature DOUBLE PRECISION NOT NULL DEFAULT 0.5,
    radar_cross_section_m2 DOUBLE PRECISION NOT NULL DEFAULT 5.0,
    tags_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_catalog_unit_category ON unit_templates(category);
CREATE INDEX idx_catalog_unit_name ON unit_templates(name);

CREATE TABLE map_object_templates (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(512) NULL,
    category VARCHAR(32) NOT NULL,
    sidc_20 VARCHAR(20) NULL,
    vector_style_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    default_asset_id UUID NULL,
    default_material_id UUID NULL,
    physics_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    tags_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_catalog_mapobj_category ON map_object_templates(category);
CREATE INDEX idx_catalog_mapobj_name ON map_object_templates(name);
