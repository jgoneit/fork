ALTER TABLE travel_plans
    DROP CONSTRAINT ck_travel_plans_start_date,
    ADD CONSTRAINT ck_travel_plans_start_date
        CHECK (
            start_date BETWEEN DATE '0001-01-01' AND DATE '5874897-12-31'
        );

ALTER TABLE plan_publications
    DROP CONSTRAINT ck_plan_publications_start_date,
    ADD CONSTRAINT ck_plan_publications_start_date
        CHECK (
            start_date BETWEEN DATE '0001-01-01' AND DATE '5874897-12-31'
        );
