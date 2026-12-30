--liquibase formatted sql

--changeset myheatplan:0019-solar-roof-side
-- Suitable sides of the roof of a building with a solar potential (DS-HH-06, US-308, ADR-0017), without geometry. The
-- position keeps the order of the import. Only a flat side, which has a slope below 10 degrees, has no direction. NaN
-- is greater than every number in PostgreSQL, so the upper limits reject it. Stored buildings have no sides until the
-- next import.
CREATE TABLE solar_roof_side (
    area_id           bigint NOT NULL,
    position          smallint NOT NULL,
    peak_power_kw     double precision NOT NULL,
    yield_kwh_per_kw  double precision NOT NULL,
    slope_degrees     double precision NOT NULL,
    direction_degrees double precision,
    CONSTRAINT solar_roof_side_pk PRIMARY KEY (area_id, position),
    CONSTRAINT solar_roof_side_solar_potential_fk
        FOREIGN KEY (area_id) REFERENCES solar_potential (area_id) ON DELETE CASCADE,
    CONSTRAINT solar_roof_side_position_check CHECK (position >= 0),
    CONSTRAINT solar_roof_side_power_check CHECK (peak_power_kw > 0 AND peak_power_kw < 'Infinity'),
    CONSTRAINT solar_roof_side_yield_check CHECK (yield_kwh_per_kw > 0 AND yield_kwh_per_kw < 'Infinity'),
    CONSTRAINT solar_roof_side_slope_check CHECK (slope_degrees BETWEEN 0 AND 90),
    CONSTRAINT solar_roof_side_direction_check CHECK (direction_degrees >= 0 AND direction_degrees < 360),
    CONSTRAINT solar_roof_side_flat_check CHECK ((slope_degrees < 10) = (direction_degrees IS NULL))
);

--rollback DROP TABLE solar_roof_side;
