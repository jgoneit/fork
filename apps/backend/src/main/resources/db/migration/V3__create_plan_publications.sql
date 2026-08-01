CREATE TABLE plan_publications (
    id UUID PRIMARY KEY,
    source_plan_id UUID NOT NULL,
    source_owner_id UUID NOT NULL,
    source_content_revision BIGINT NOT NULL,
    share_token VARCHAR(64) NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE NOT NULL,
    title VARCHAR(160) NOT NULL,
    destination VARCHAR(160) NOT NULL,
    zone_id VARCHAR(64) NOT NULL,
    start_date DATE NOT NULL,
    immediate_source_publication_id UUID,
    root_source_publication_id UUID,
    CONSTRAINT fk_plan_publications_source_plan
        FOREIGN KEY (source_plan_id) REFERENCES travel_plans (id) ON DELETE RESTRICT,
    CONSTRAINT uq_plan_publications_source_revision
        UNIQUE (source_plan_id, source_content_revision),
    CONSTRAINT uq_plan_publications_share_token
        UNIQUE (share_token),
    CONSTRAINT ck_plan_publications_source_revision
        CHECK (source_content_revision >= 1),
    CONSTRAINT ck_plan_publications_lineage_pair
        CHECK (
            (immediate_source_publication_id IS NULL)
            = (root_source_publication_id IS NULL)
        )
);

ALTER TABLE plan_publications
    ADD CONSTRAINT fk_plan_publications_immediate_source
        FOREIGN KEY (immediate_source_publication_id)
        REFERENCES plan_publications (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_plan_publications_root_source
        FOREIGN KEY (root_source_publication_id)
        REFERENCES plan_publications (id)
        ON DELETE RESTRICT;

CREATE TABLE publication_days (
    id UUID PRIMARY KEY,
    publication_id UUID NOT NULL,
    day_number INTEGER NOT NULL,
    CONSTRAINT fk_publication_days_publication
        FOREIGN KEY (publication_id) REFERENCES plan_publications (id) ON DELETE RESTRICT,
    CONSTRAINT uq_publication_days_publication_number
        UNIQUE (publication_id, day_number),
    CONSTRAINT ck_publication_days_number
        CHECK (day_number >= 1)
);

CREATE TABLE publication_items (
    id UUID PRIMARY KEY,
    publication_day_id UUID NOT NULL,
    sort_order INTEGER NOT NULL,
    place_id UUID NOT NULL,
    place_name VARCHAR(200) NOT NULL,
    place_address VARCHAR(500),
    place_latitude NUMERIC(9, 6),
    place_longitude NUMERIC(10, 6),
    local_time TIME WITHOUT TIME ZONE,
    note VARCHAR(2000),
    CONSTRAINT fk_publication_items_day
        FOREIGN KEY (publication_day_id) REFERENCES publication_days (id) ON DELETE RESTRICT,
    CONSTRAINT uq_publication_items_day_sort
        UNIQUE (publication_day_id, sort_order),
    CONSTRAINT ck_publication_items_sort_order
        CHECK (sort_order >= 0),
    CONSTRAINT ck_publication_items_coordinate_pair
        CHECK ((place_latitude IS NULL) = (place_longitude IS NULL)),
    CONSTRAINT ck_publication_items_latitude
        CHECK (place_latitude IS NULL OR place_latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_publication_items_longitude
        CHECK (place_longitude IS NULL OR place_longitude BETWEEN -180 AND 180)
);

CREATE INDEX ix_publication_items_place
    ON publication_items (place_id);
