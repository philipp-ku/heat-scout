--liquibase formatted sql

--changeset heatscout:0014-geothermal-permission
-- Data set of the geothermal permission, Berlin (DS-BER-03).
ALTER TABLE data_version
    DROP CONSTRAINT data_version_data_set_check,
    ADD CONSTRAINT data_version_data_set_check
        CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL', 'BUILDINGS',
                            'GEOTHERMAL_PERMISSION'));

ALTER TABLE building_check_area
    DROP CONSTRAINT building_check_area_kind_check,
    ADD CONSTRAINT building_check_area_kind_check
        CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE', 'BUILDING_TYPE', 'BUILDING_AGE',
                        'GEOTHERMAL_PERMISSION'));

-- Whether the water authority permits geothermal use in an area and with which measures (US-305, ADR-0015).
-- NULL means that the source gives no usable value; WATER is a value of the source.
CREATE TABLE geothermal_permission (
    area_id         bigint NOT NULL,
    permission_type text,
    CONSTRAINT geothermal_permission_pk PRIMARY KEY (area_id),
    CONSTRAINT geothermal_permission_area_fk
        FOREIGN KEY (area_id) REFERENCES building_check_area (id) ON DELETE CASCADE,
    CONSTRAINT geothermal_permission_type_check
        CHECK (permission_type IN ('NO_FURTHER_MEASURES', 'FIRST_BOREHOLE_SUPERVISED',
                                   'ALL_BOREHOLES_SUPERVISED_AND_MONITORED', 'NOT_PERMITTED', 'WATER'))
);

-- The rollback restores the old data set check first: it fails on purpose if versions of the geothermal
-- permission exist, because the old schema cannot represent them. Delete these versions before the rollback.
--rollback ALTER TABLE data_version DROP CONSTRAINT data_version_data_set_check, ADD CONSTRAINT data_version_data_set_check CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL', 'BUILDINGS'));
--rollback DROP TABLE geothermal_permission;
--rollback ALTER TABLE building_check_area DROP CONSTRAINT building_check_area_kind_check, ADD CONSTRAINT building_check_area_kind_check CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE', 'BUILDING_TYPE', 'BUILDING_AGE'));
