--liquibase formatted sql

--changeset heatscout:0015-solar-potential
-- Data set of the solar potential of the buildings, Berlin (DS-BER-04).
ALTER TABLE data_version
    DROP CONSTRAINT data_version_data_set_check,
    ADD CONSTRAINT data_version_data_set_check
        CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL', 'BUILDINGS',
                            'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL'));

ALTER TABLE building_check_area
    DROP CONSTRAINT building_check_area_kind_check,
    ADD CONSTRAINT building_check_area_kind_check
        CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE', 'BUILDING_TYPE', 'BUILDING_AGE',
                        'GEOTHERMAL_PERMISSION', 'SOLAR_POTENTIAL'));

-- Solar potential of a building (ADR-0015, ADR-0016). NULL means that the source gives no usable value; 0 modules
-- is a value and means no suitable roof area. The three numbers are only usable together.
CREATE TABLE solar_potential (
    area_id          bigint NOT NULL,
    suitable_area_m2 double precision,
    module_count     integer,
    peak_power_kw    double precision,
    monument         boolean,
    calculator_url   text,
    CONSTRAINT solar_potential_pk PRIMARY KEY (area_id),
    CONSTRAINT solar_potential_area_fk
        FOREIGN KEY (area_id) REFERENCES building_check_area (id) ON DELETE CASCADE,
    CONSTRAINT solar_potential_capacity_complete_check
        CHECK (num_nulls(suitable_area_m2, module_count, peak_power_kw) IN (0, 3)),
    -- PostgreSQL sorts NaN above Infinity, so the upper bound rejects both.
    CONSTRAINT solar_potential_suitable_area_check
        CHECK (suitable_area_m2 >= 0 AND suitable_area_m2 < 'Infinity'),
    CONSTRAINT solar_potential_module_count_check CHECK (module_count >= 0),
    CONSTRAINT solar_potential_peak_power_check
        CHECK (peak_power_kw >= 0 AND peak_power_kw < 'Infinity')
);

-- The rollback restores the old data set check first: it fails on purpose if versions of the solar potential
-- exist, because the old schema cannot represent them. Delete these versions before the rollback.
--rollback ALTER TABLE data_version DROP CONSTRAINT data_version_data_set_check, ADD CONSTRAINT data_version_data_set_check CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL', 'BUILDINGS', 'GEOTHERMAL_PERMISSION'));
--rollback DROP TABLE solar_potential;
--rollback ALTER TABLE building_check_area DROP CONSTRAINT building_check_area_kind_check, ADD CONSTRAINT building_check_area_kind_check CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE', 'BUILDING_TYPE', 'BUILDING_AGE', 'GEOTHERMAL_PERMISSION'));
