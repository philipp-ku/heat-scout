--liquibase formatted sql

--changeset heatscout:0017-heating-mix
-- Data set of the heating mix, Hamburg (DS-HH-01).
ALTER TABLE data_version
    DROP CONSTRAINT data_version_data_set_check,
    ADD CONSTRAINT data_version_data_set_check
        CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL', 'BUILDINGS',
                            'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL', 'GROUND_SOURCE_YIELD', 'HEATING_MIX'));

ALTER TABLE building_check_area
    DROP CONSTRAINT building_check_area_kind_check,
    ADD CONSTRAINT building_check_area_kind_check
        CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE', 'BUILDING_TYPE', 'BUILDING_AGE',
                        'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL', 'GROUND_SOURCE_YIELD', 'HEATING_MIX'));

-- Shares of the buildings of an area per heating type in whole percent (US-304, ADR-0015). They are only usable
-- together; NULL means that the source gives no usable ones, which is not the same as 100 percent unknown. How far
-- their sum may be from 100 is decided by the import.
CREATE TABLE heating_mix (
    area_id              bigint NOT NULL,
    heat_network_percent smallint,
    electric_percent     smallint,
    biogenic_percent     smallint,
    fossil_percent       smallint,
    unknown_percent      smallint,
    CONSTRAINT heating_mix_pk PRIMARY KEY (area_id),
    CONSTRAINT heating_mix_area_fk
        FOREIGN KEY (area_id) REFERENCES building_check_area (id) ON DELETE CASCADE,
    CONSTRAINT heating_mix_shares_check
        CHECK (num_nonnulls(heat_network_percent, electric_percent, biogenic_percent, fossil_percent,
                            unknown_percent) IN (0, 5)
               AND heat_network_percent BETWEEN 0 AND 100
               AND electric_percent BETWEEN 0 AND 100
               AND biogenic_percent BETWEEN 0 AND 100
               AND fossil_percent BETWEEN 0 AND 100
               AND unknown_percent BETWEEN 0 AND 100)
);

-- The rollback restores the old data set check first: it fails on purpose if versions of the heating mix exist,
-- because the old schema cannot represent them. Delete these versions before the rollback.
--rollback ALTER TABLE data_version DROP CONSTRAINT data_version_data_set_check, ADD CONSTRAINT data_version_data_set_check CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL', 'BUILDINGS', 'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL', 'GROUND_SOURCE_YIELD'));
--rollback DROP TABLE heating_mix;
--rollback ALTER TABLE building_check_area DROP CONSTRAINT building_check_area_kind_check, ADD CONSTRAINT building_check_area_kind_check CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE', 'BUILDING_TYPE', 'BUILDING_AGE', 'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL', 'GROUND_SOURCE_YIELD'));
