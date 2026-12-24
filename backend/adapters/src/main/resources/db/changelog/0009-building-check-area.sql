--liquibase formatted sql

--changeset heatscout:0009-building-check-area
-- Data set of the heat pump potential, Hamburg (DS-HH-03).
ALTER TABLE data_version
    DROP CONSTRAINT data_version_data_set_check,
    ADD CONSTRAINT data_version_data_set_check
        CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL'));

-- Area of one data version with one building check fact, stored in EPSG:4326 (ADR-0005, ADR-0015).
-- The spatial index comes with its query in #104.
CREATE TABLE building_check_area (
    id              bigint GENERATED ALWAYS AS IDENTITY,
    data_version_id bigint                        NOT NULL,
    city            text                          NOT NULL,
    area_key        text                          NOT NULL,
    kind            text                          NOT NULL,
    geom            geometry(MultiPolygon, 4326)  NOT NULL,
    CONSTRAINT building_check_area_pk PRIMARY KEY (id),
    CONSTRAINT building_check_area_data_version_fk
        FOREIGN KEY (data_version_id) REFERENCES data_version (id) ON DELETE CASCADE,
    CONSTRAINT building_check_area_city_check CHECK (city IN ('BERLIN', 'HAMBURG')),
    CONSTRAINT building_check_area_kind_check
        CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE')),
    CONSTRAINT building_check_area_version_kind_key_uk UNIQUE (data_version_id, kind, area_key)
);
-- The unique constraint also serves lookups and cascades by data_version_id.

-- Share of the buildings of an area that could theoretically be heated with the heat pump type of its kind.
-- NULL means that the source gives no usable value; it is never stored as 0.
CREATE TABLE heat_pump_potential (
    area_id                bigint NOT NULL,
    building_share_percent smallint,
    CONSTRAINT heat_pump_potential_pk PRIMARY KEY (area_id),
    CONSTRAINT heat_pump_potential_area_fk
        FOREIGN KEY (area_id) REFERENCES building_check_area (id) ON DELETE CASCADE,
    CONSTRAINT heat_pump_potential_share_check CHECK (building_share_percent BETWEEN 0 AND 100)
);

-- The rollback restores the old check first: it fails on purpose if versions of the heat pump potential
-- exist, because the old schema cannot represent them. Delete these versions before the rollback.
--rollback ALTER TABLE data_version DROP CONSTRAINT data_version_data_set_check, ADD CONSTRAINT data_version_data_set_check CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES'));
--rollback DROP TABLE heat_pump_potential;
--rollback DROP TABLE building_check_area;
