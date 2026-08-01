ALTER TABLE travel_plans
    ADD CONSTRAINT ck_travel_plans_start_date
        CHECK (start_date BETWEEN DATE '0001-01-01' AND DATE '9999-12-31');

ALTER TABLE plan_publications
    ADD CONSTRAINT ck_plan_publications_start_date
        CHECK (start_date BETWEEN DATE '0001-01-01' AND DATE '9999-12-31');
