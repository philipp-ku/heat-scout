--liquibase formatted sql

--changeset heatscout:0004-supply-statement
-- Outlook statement of a heat supply area (ADR-0004).
CREATE TABLE supply_statement (
    id             bigint GENERATED ALWAYS AS IDENTITY,
    area_id        bigint   NOT NULL,
    kind           text     NOT NULL,
    reference_year smallint NOT NULL,
    category       text     NOT NULL,
    qualifier      text,
    expected_from  smallint,
    expected_until smallint,
    network_kind   text,
    CONSTRAINT supply_statement_pk PRIMARY KEY (id),
    CONSTRAINT supply_statement_area_fk
        FOREIGN KEY (area_id) REFERENCES heat_supply_area (id) ON DELETE CASCADE,
    CONSTRAINT supply_statement_kind_check
        CHECK (kind IN ('STATUS_QUO', 'BASE_YEAR', 'TARGET')),
    CONSTRAINT supply_statement_category_check
        CHECK (category IN ('HEAT_NETWORK_EXISTING', 'HEAT_NETWORK_PLANNED', 'HEAT_NETWORK_POSSIBLE',
                            'DECENTRALISED', 'NO_RELEVANT_HEAT_DEMAND', 'NO_INFORMATION', 'UNKNOWN')),
    CONSTRAINT supply_statement_qualifier_check
        CHECK (qualifier IN ('HIGH_SUITABILITY', 'SUITABILITY_GIVEN', 'OWN_INITIATIVE_REQUIRED',
                             'EQUALLY_SUITED_FOR_DECENTRALISED')),
    CONSTRAINT supply_statement_network_kind_check
        CHECK (network_kind IN ('DISTRICT_HEATING_EXTENSION', 'NEW_HEAT_NETWORK')),
    CONSTRAINT supply_statement_expected_period_check
        CHECK (expected_from IS NULL OR expected_until IS NULL OR expected_from <= expected_until),
    CONSTRAINT supply_statement_area_kind_year_uk UNIQUE (area_id, kind, reference_year)
);
-- The unique constraint also serves lookups and cascades by area_id.
--rollback DROP TABLE supply_statement;
