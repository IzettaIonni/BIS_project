CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE users (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         varchar(255) NOT NULL,
    password_hash varchar(255) NOT NULL,
    full_name     varchar(255) NOT NULL,
    phone         varchar(64),
    role          varchar(16)  NOT NULL,
    created_at    timestamptz  NOT NULL,
    CONSTRAINT ck_users_role CHECK (role IN ('CLIENT', 'TRAINER', 'STAFF', 'ADMIN'))
);
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));
CREATE INDEX ix_users_role ON users (role);

CREATE TABLE trainers (
    id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id   bigint NOT NULL REFERENCES users (id),
    bio       text,
    photo_url varchar(1024),
    CONSTRAINT uq_trainers_user UNIQUE (user_id)
);

CREATE TABLE trainer_specializations (
    trainer_id     bigint       NOT NULL REFERENCES trainers (id) ON DELETE CASCADE,
    specialization varchar(255) NOT NULL,
    PRIMARY KEY (trainer_id, specialization)
);
CREATE INDEX ix_trainer_specializations_spec ON trainer_specializations (specialization);

CREATE TABLE gym_classes (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          varchar(255) NOT NULL,
    type          varchar(64)  NOT NULL,
    trainer_id    bigint       NOT NULL REFERENCES trainers (id),
    start_time    timestamptz  NOT NULL,
    duration_min  integer      NOT NULL,
    end_time      timestamptz  NOT NULL,
    room          varchar(64)  NOT NULL,
    capacity      integer      NOT NULL,
    status        varchar(16)  NOT NULL,
    cancel_reason varchar(1024),
    CONSTRAINT ck_classes_duration CHECK (duration_min BETWEEN 15 AND 240),
    CONSTRAINT ck_classes_capacity CHECK (capacity >= 1),
    CONSTRAINT ck_classes_time CHECK (end_time > start_time),
    CONSTRAINT ck_classes_status CHECK (status IN ('SCHEDULED', 'CANCELLED', 'FINISHED')),
    CONSTRAINT ex_classes_trainer_time EXCLUDE USING gist
        (trainer_id WITH =, tstzrange(start_time, end_time) WITH &&) WHERE (status = 'SCHEDULED'),
    CONSTRAINT ex_classes_room_time EXCLUDE USING gist
        (room WITH =, tstzrange(start_time, end_time) WITH &&) WHERE (status = 'SCHEDULED')
);
CREATE INDEX ix_classes_start ON gym_classes (start_time);
CREATE INDEX ix_classes_trainer_start ON gym_classes (trainer_id, start_time);
CREATE INDEX ix_classes_status_end ON gym_classes (status, end_time);

CREATE TABLE bookings (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    client_id       bigint      NOT NULL REFERENCES users (id),
    class_id        bigint      NOT NULL REFERENCES gym_classes (id),
    status          varchar(16) NOT NULL,
    booked_at       timestamptz NOT NULL,
    cancelled_at    timestamptz,
    checked_in_at   timestamptz,
    idempotency_key uuid,
    CONSTRAINT ck_bookings_status CHECK (status IN ('BOOKED', 'CANCELLED', 'ATTENDED', 'NO_SHOW')),
    CONSTRAINT uq_bookings_idempotency UNIQUE (client_id, idempotency_key)
);
CREATE UNIQUE INDEX uq_bookings_active ON bookings (client_id, class_id) WHERE status = 'BOOKED';
CREATE INDEX ix_bookings_class_status ON bookings (class_id, status);
CREATE INDEX ix_bookings_client_status ON bookings (client_id, status);

CREATE TABLE membership_plans (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          varchar(255) NOT NULL,
    duration_days integer      NOT NULL,
    visit_limit   integer,
    price         integer      NOT NULL,
    CONSTRAINT ck_plans_duration CHECK (duration_days >= 1),
    CONSTRAINT ck_plans_visit_limit CHECK (visit_limit IS NULL OR visit_limit >= 1),
    CONSTRAINT ck_plans_price CHECK (price >= 0)
);

CREATE TABLE memberships (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    client_id   bigint      NOT NULL REFERENCES users (id),
    plan_id     bigint      NOT NULL REFERENCES membership_plans (id),
    start_date  date        NOT NULL,
    end_date    date        NOT NULL,
    visits_left integer,
    status      varchar(16) NOT NULL,
    CONSTRAINT ck_memberships_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_memberships_visits CHECK (visits_left IS NULL OR visits_left >= 0),
    CONSTRAINT ck_memberships_status CHECK (status IN ('ACTIVE', 'EXPIRED', 'FROZEN'))
);
CREATE INDEX ix_memberships_client_status ON memberships (client_id, status);
CREATE INDEX ix_memberships_status_end ON memberships (status, end_date);

CREATE TABLE visits (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id       bigint      NOT NULL REFERENCES users (id),
    gate          varchar(64),
    checked_in_at timestamptz NOT NULL,
    booking_id    bigint REFERENCES bookings (id)
);
CREATE INDEX ix_visits_user_checked_in ON visits (user_id, checked_in_at DESC);

CREATE TABLE devices (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      bigint       NOT NULL REFERENCES users (id),
    provider     varchar(64)  NOT NULL,
    name         varchar(255) NOT NULL,
    status       varchar(16)  NOT NULL,
    connected_at timestamptz,
    last_sync_at timestamptz,
    CONSTRAINT ck_devices_status CHECK (status IN ('CONNECTED', 'PENDING', 'ERROR', 'DISCONNECTED'))
);
CREATE INDEX ix_devices_user ON devices (user_id);

CREATE TABLE metrics (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     bigint           NOT NULL REFERENCES users (id),
    device_id   bigint           NOT NULL REFERENCES devices (id),
    type        varchar(32)      NOT NULL,
    value       double precision NOT NULL,
    unit        varchar(32)      NOT NULL,
    recorded_at timestamptz      NOT NULL,
    CONSTRAINT ck_metrics_type CHECK (type IN ('HEART_RATE', 'STEPS', 'CALORIES', 'WORKOUT_DURATION'))
);
CREATE INDEX ix_metrics_user_recorded ON metrics (user_id, recorded_at);
CREATE INDEX ix_metrics_user_type_recorded ON metrics (user_id, type, recorded_at);

CREATE TABLE refresh_tokens (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    bigint       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash varchar(255) NOT NULL,
    expires_at timestamptz  NOT NULL,
    revoked    boolean      NOT NULL DEFAULT false,
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);
CREATE INDEX ix_refresh_tokens_active ON refresh_tokens (user_id) WHERE revoked = false;

CREATE TABLE used_qr_nonces (
    nonce      varchar(255) PRIMARY KEY,
    expires_at timestamptz NOT NULL
);
CREATE INDEX ix_used_qr_nonces_expires ON used_qr_nonces (expires_at);

CREATE TABLE assistant_messages (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    bigint      NOT NULL REFERENCES users (id),
    role       varchar(16) NOT NULL,
    text       text        NOT NULL,
    source     varchar(16),
    created_at timestamptz NOT NULL,
    CONSTRAINT ck_assistant_role CHECK (role IN ('USER', 'ASSISTANT')),
    CONSTRAINT ck_assistant_source CHECK (source IS NULL OR source IN ('LLM', 'FALLBACK'))
);
CREATE INDEX ix_assistant_user_created ON assistant_messages (user_id, created_at DESC);
