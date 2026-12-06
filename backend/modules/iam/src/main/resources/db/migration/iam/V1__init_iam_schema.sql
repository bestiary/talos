-- IAM schema tables (isolated inside schema: iam)

CREATE TABLE roles (
    code VARCHAR(32) PRIMARY KEY,
    name_uk VARCHAR(128) NOT NULL,
    name_en VARCHAR(128) NOT NULL,
    description_uk VARCHAR(512) NOT NULL,
    description_en VARCHAR(512) NOT NULL,
    permissions_jsonb JSONB NOT NULL DEFAULT '[]'::jsonb
);

CREATE TABLE users (
    id UUID PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    display_name VARCHAR(128) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role_code VARCHAR(32) NOT NULL REFERENCES roles(code),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_iam_users_role ON users(role_code);
CREATE INDEX idx_iam_users_active ON users(active);

CREATE TABLE classroom_seats (
    id UUID PRIMARY KEY,
    seat_number INTEGER NOT NULL UNIQUE,
    seat_code VARCHAR(32) NOT NULL UNIQUE,
    label VARCHAR(128) NOT NULL,
    default_role_code VARCHAR(32) NOT NULL REFERENCES roles(code),
    assigned_user_id UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    assigned_oob_node_ref VARCHAR(128) NULL,
    quick_login_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(24) NOT NULL DEFAULT 'OFFLINE',
    last_ip VARCHAR(64) NULL,
    last_seen_at TIMESTAMPTZ NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_iam_seats_role ON classroom_seats(default_role_code);
CREATE INDEX idx_iam_seats_status ON classroom_seats(status);

CREATE TABLE user_sessions (
    id UUID PRIMARY KEY,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    seat_id UUID NULL REFERENCES classroom_seats(id) ON DELETE SET NULL,
    active_role_code VARCHAR(32) NOT NULL REFERENCES roles(code),
    ip_address VARCHAR(64) NULL,
    user_agent VARCHAR(255) NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX idx_iam_sessions_user ON user_sessions(user_id);
CREATE INDEX idx_iam_sessions_seat_active ON user_sessions(seat_id, revoked, expires_at);

CREATE TABLE classroom_settings (
    id SMALLINT PRIMARY KEY,
    classroom_name VARCHAR(128) NOT NULL,
    quick_seat_login_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    max_seats INTEGER NOT NULL DEFAULT 32,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE audit_log (
    id BIGSERIAL PRIMARY KEY,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actor_user_id UUID NULL,
    actor_username VARCHAR(64) NOT NULL,
    actor_role VARCHAR(32) NOT NULL,
    seat_code VARCHAR(32) NULL,
    action VARCHAR(64) NOT NULL,
    target_type VARCHAR(64) NULL,
    target_id VARCHAR(128) NULL,
    details_jsonb JSONB NOT NULL DEFAULT '{}'::jsonb,
    ip_address VARCHAR(64) NULL
);

CREATE INDEX idx_iam_audit_occurred ON audit_log(occurred_at DESC);
CREATE INDEX idx_iam_audit_action ON audit_log(action);
CREATE INDEX idx_iam_audit_actor ON audit_log(actor_username);
