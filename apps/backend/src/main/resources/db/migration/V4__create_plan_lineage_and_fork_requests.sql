CREATE TABLE plan_lineage (
    target_plan_id UUID PRIMARY KEY,
    source_publication_id UUID NOT NULL,
    root_publication_id UUID NOT NULL,
    forked_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_plan_lineage_target_plan
        FOREIGN KEY (target_plan_id) REFERENCES travel_plans (id) ON DELETE RESTRICT,
    CONSTRAINT fk_plan_lineage_source_publication
        FOREIGN KEY (source_publication_id) REFERENCES plan_publications (id) ON DELETE RESTRICT,
    CONSTRAINT fk_plan_lineage_root_publication
        FOREIGN KEY (root_publication_id) REFERENCES plan_publications (id) ON DELETE RESTRICT
);

CREATE TABLE plan_fork_requests (
    owner_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    source_publication_id UUID NOT NULL,
    target_plan_id UUID NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_plan_fork_requests
        PRIMARY KEY (owner_id, idempotency_key),
    CONSTRAINT fk_plan_fork_requests_source_publication
        FOREIGN KEY (source_publication_id) REFERENCES plan_publications (id) ON DELETE RESTRICT,
    CONSTRAINT fk_plan_fork_requests_target_plan
        FOREIGN KEY (target_plan_id) REFERENCES travel_plans (id) ON DELETE RESTRICT
);
