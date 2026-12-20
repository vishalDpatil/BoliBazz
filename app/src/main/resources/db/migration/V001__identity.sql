-- Module 1: accounts (C-51) and server-side sessions (Spring Session JDBC).

CREATE TABLE app_user (
    id                   uuid        PRIMARY KEY,
    username             text        NOT NULL CHECK (username ~ '^[a-z0-9._-]{3,30}$'),
    display_name         text        NOT NULL CHECK (char_length(display_name) BETWEEN 1 AND 60),
    phone                text        NULL,
    password_hash        text        NOT NULL,
    is_platform_admin    boolean     NOT NULL DEFAULT false,
    must_change_password boolean     NOT NULL DEFAULT true,
    status               text        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    failed_attempts      int         NOT NULL DEFAULT 0,
    locked_until         timestamptz NULL,
    credential_version   int         NOT NULL DEFAULT 1,
    last_sign_in_at      timestamptz NULL,
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    version              int         NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX app_user_username_uq ON app_user (lower(username));

-- Spring Session JDBC (PostgreSQL schema from spring-session-jdbc).
CREATE TABLE spring_session (
    primary_id            char(36)     NOT NULL,
    session_id            char(36)     NOT NULL,
    creation_time         bigint       NOT NULL,
    last_access_time      bigint       NOT NULL,
    max_inactive_interval int          NOT NULL,
    expiry_time           bigint       NOT NULL,
    principal_name        varchar(100),
    CONSTRAINT spring_session_pk PRIMARY KEY (primary_id)
);
CREATE UNIQUE INDEX spring_session_ix1 ON spring_session (session_id);
CREATE INDEX spring_session_ix2 ON spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session (principal_name);

CREATE TABLE spring_session_attributes (
    session_primary_id char(36)     NOT NULL,
    attribute_name     varchar(200) NOT NULL,
    attribute_bytes    bytea        NOT NULL,
    CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name),
    CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id)
        REFERENCES spring_session (primary_id) ON DELETE CASCADE
);
