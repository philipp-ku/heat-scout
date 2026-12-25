--liquibase formatted sql

--changeset heatscout:0016-ground-source-yield
-- Data set of the ground-source yield, Berlin (DS-BER-05).
ALTER TABLE data_version
    DROP CONSTRAINT data_version_data_set_check,
    ADD CONSTRAINT data_version_data_set_check
        CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL', 'BUILDINGS',
                            'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL', 'GROUND_SOURCE_YIELD'));

ALTER TABLE building_check_area
    DROP CONSTRAINT building_check_area_kind_check,
    ADD CONSTRAINT building_check_area_kind_check
        CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE', 'BUILDING_TYPE', 'BUILDING_AGE',
                        'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL', 'GROUND_SOURCE_YIELD'));

-- How much heat the ground of an area gives to boreholes, as a class in W/m that is valid for the depth and the
-- operating hours of its row (US-307, ADR-0015). NULL means that the source gives no usable class, or water.
CREATE TABLE ground_source_yield (
    area_id                  bigint  NOT NULL,
    yield_class              text,
    borehole_depth_metres    integer NOT NULL,
    operating_hours_per_year integer NOT NULL,
    CONSTRAINT ground_source_yield_pk PRIMARY KEY (area_id),
    CONSTRAINT ground_source_yield_area_fk
        FOREIGN KEY (area_id) REFERENCES building_check_area (id) ON DELETE CASCADE,
    CONSTRAINT ground_source_yield_class_check
        CHECK (yield_class IN ('UP_TO_25', 'FROM_25_TO_30', 'FROM_30_TO_35', 'FROM_35_TO_40', 'FROM_40_TO_45',
                               'ABOVE_45')),
    CONSTRAINT ground_source_yield_depth_check CHECK (borehole_depth_metres > 0),
    CONSTRAINT ground_source_yield_hours_check CHECK (operating_hours_per_year > 0)
);

-- The rollback restores the old data set check first: it fails on purpose if versions of the ground-source yield
-- exist, because the old schema cannot represent them. Delete these versions before the rollback.
--rollback ALTER TABLE data_version DROP CONSTRAINT data_version_data_set_check, ADD CONSTRAINT data_version_data_set_check CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL', 'BUILDINGS', 'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL'));
--rollback DROP TABLE ground_source_yield;
--rollback ALTER TABLE building_check_area DROP CONSTRAINT building_check_area_kind_check, ADD CONSTRAINT building_check_area_kind_check CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE', 'BUILDING_TYPE', 'BUILDING_AGE', 'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL'));
