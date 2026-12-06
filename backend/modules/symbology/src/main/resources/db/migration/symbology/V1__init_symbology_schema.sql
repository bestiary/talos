-- Symbology schema tables (isolated inside schema: symbology)

CREATE TABLE saved_symbols (
    id UUID PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    standard VARCHAR(16) NOT NULL DEFAULT 'APP6',
    sidc_20 VARCHAR(20) NOT NULL,
    amplifiers_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    tags_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb,
    category VARCHAR(64) NULL,
    notes VARCHAR(512) NULL,
    owner_id UUID NULL,
    owner_username VARCHAR(64) NOT NULL DEFAULT 'system',
    is_system_preset BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_symbology_saved_sidc ON saved_symbols(sidc_20);
CREATE INDEX idx_symbology_saved_category ON saved_symbols(category);
CREATE INDEX idx_symbology_saved_owner ON saved_symbols(owner_id);

CREATE TABLE sidc_translations_ua (
    id BIGSERIAL PRIMARY KEY,
    scope VARCHAR(32) NOT NULL,
    symbol_set VARCHAR(4) NOT NULL DEFAULT '',
    code VARCHAR(32) NOT NULL,
    name_uk VARCHAR(256) NOT NULL,
    name_en VARCHAR(256) NOT NULL,
    keywords_uk VARCHAR(512) NOT NULL DEFAULT '',
    CONSTRAINT uq_sidc_translation UNIQUE (scope, symbol_set, code)
);

CREATE INDEX idx_sidc_translations_scope ON sidc_translations_ua(scope, symbol_set);
