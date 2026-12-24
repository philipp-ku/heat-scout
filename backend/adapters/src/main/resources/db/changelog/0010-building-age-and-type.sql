--liquibase formatted sql

--changeset heatscout:0010-building-age-and-type
-- Data set of the building type and building age, Berlin (DS-BER-01, next to the heat supply areas).
ALTER TABLE data_version
    DROP CONSTRAINT data_version_data_set_check,
    ADD CONSTRAINT data_version_data_set_check
        CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL', 'BUILDINGS'));

ALTER TABLE building_check_area
    DROP CONSTRAINT building_check_area_kind_check,
    ADD CONSTRAINT building_check_area_kind_check
        CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE', 'BUILDING_TYPE', 'BUILDING_AGE'));

-- Predominant building type of an area (ADR-0015). NULL means that the source gives no usable value;
-- UNKNOWN is a value of the source.
CREATE TABLE building_type (
    area_id  bigint NOT NULL,
    category text,
    CONSTRAINT building_type_pk PRIMARY KEY (area_id),
    CONSTRAINT building_type_area_fk
        FOREIGN KEY (area_id) REFERENCES building_check_area (id) ON DELETE CASCADE,
    CONSTRAINT building_type_category_check
        CHECK (category IN ('DETACHED_HOUSE', 'TERRACED_HOUSE', 'APARTMENT_BUILDING', 'LARGE_APARTMENT_BUILDING',
                            'NON_RESIDENTIAL_BUILDING', 'UNKNOWN'))
);

-- Predominant age of the residential buildings of an area (ADR-0015). NULL means that the source gives no
-- usable value; MIXED and NO_RESIDENTIAL_BUILDINGS are values of the source.
CREATE TABLE building_age (
    area_id   bigint NOT NULL,
    age_class text,
    CONSTRAINT building_age_pk PRIMARY KEY (area_id),
    CONSTRAINT building_age_area_fk
        FOREIGN KEY (area_id) REFERENCES building_check_area (id) ON DELETE CASCADE,
    CONSTRAINT building_age_age_class_check
        CHECK (age_class IN ('BEFORE_1919', 'FROM_1919_TO_1948', 'FROM_1949_TO_1978', 'FROM_1979_TO_1990',
                             'FROM_1991_TO_2000', 'FROM_2001_TO_2010', 'FROM_2011_TO_2019', 'SINCE_2020',
                             'MIXED', 'NO_RESIDENTIAL_BUILDINGS'))
);

-- The rollback restores the old data set check first: it fails on purpose if versions of the buildings
-- exist, because the old schema cannot represent them. Delete these versions before the rollback.
--rollback ALTER TABLE data_version DROP CONSTRAINT data_version_data_set_check, ADD CONSTRAINT data_version_data_set_check CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES', 'HEAT_PUMP_POTENTIAL'));
--rollback DROP TABLE building_age;
--rollback DROP TABLE building_type;
--rollback ALTER TABLE building_check_area DROP CONSTRAINT building_check_area_kind_check, ADD CONSTRAINT building_check_area_kind_check CHECK (kind IN ('HEAT_PUMP_GROUND_SOURCE', 'HEAT_PUMP_AIR_SOURCE'));
