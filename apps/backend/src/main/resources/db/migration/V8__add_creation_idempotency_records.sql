CREATE TABLE place_registration_requests (
    idempotency_key VARCHAR(128) PRIMARY KEY,
    request_hash VARCHAR(64) NOT NULL,
    target_place_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_place_registration_key_not_blank
        CHECK (btrim(idempotency_key) <> ''),
    CONSTRAINT chk_place_registration_hash
        CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT fk_place_registration_target
        FOREIGN KEY (target_place_id) REFERENCES places (id) ON DELETE RESTRICT
);

CREATE TABLE plan_creation_requests (
    owner_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    target_plan_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (owner_id, idempotency_key),
    CONSTRAINT chk_plan_creation_key_not_blank
        CHECK (btrim(idempotency_key) <> ''),
    CONSTRAINT chk_plan_creation_hash
        CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT fk_plan_creation_target
        FOREIGN KEY (target_plan_id) REFERENCES travel_plans (id) ON DELETE RESTRICT
);
