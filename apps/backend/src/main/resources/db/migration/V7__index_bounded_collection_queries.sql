CREATE INDEX ix_places_updated_id
    ON places (updated_at DESC, id ASC);

CREATE INDEX ix_travel_plans_owner_updated_id
    ON travel_plans (owner_id, updated_at DESC, id ASC);
