CREATE TABLE travel_plans (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    title VARCHAR(160) NOT NULL,
    destination VARCHAR(160) NOT NULL,
    zone_id VARCHAR(64) NOT NULL,
    start_date DATE NOT NULL,
    lock_version BIGINT NOT NULL,
    content_revision BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_travel_plans_content_revision
        CHECK (content_revision >= 1)
);

CREATE INDEX ix_travel_plans_owner
    ON travel_plans (owner_id);

CREATE TABLE travel_days (
    id UUID PRIMARY KEY,
    plan_id UUID NOT NULL,
    day_number INTEGER NOT NULL,
    CONSTRAINT fk_travel_days_plan
        FOREIGN KEY (plan_id) REFERENCES travel_plans (id) ON DELETE RESTRICT,
    CONSTRAINT uq_travel_days_plan_number
        UNIQUE (plan_id, day_number),
    CONSTRAINT ck_travel_days_number
        CHECK (day_number >= 1)
);

CREATE TABLE plan_items (
    id UUID PRIMARY KEY,
    day_id UUID NOT NULL,
    sort_order INTEGER NOT NULL,
    place_id UUID NOT NULL,
    place_name VARCHAR(200) NOT NULL,
    place_address VARCHAR(500),
    place_latitude NUMERIC(9, 6),
    place_longitude NUMERIC(10, 6),
    local_time TIME WITHOUT TIME ZONE,
    note VARCHAR(2000),
    CONSTRAINT fk_plan_items_day
        FOREIGN KEY (day_id) REFERENCES travel_days (id) ON DELETE RESTRICT,
    CONSTRAINT uq_plan_items_day_sort
        UNIQUE (day_id, sort_order) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_plan_items_sort_order
        CHECK (sort_order >= 0),
    CONSTRAINT ck_plan_items_coordinate_pair
        CHECK ((place_latitude IS NULL) = (place_longitude IS NULL)),
    CONSTRAINT ck_plan_items_latitude
        CHECK (place_latitude IS NULL OR place_latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_plan_items_longitude
        CHECK (place_longitude IS NULL OR place_longitude BETWEEN -180 AND 180)
);

CREATE INDEX ix_plan_items_place
    ON plan_items (place_id);
