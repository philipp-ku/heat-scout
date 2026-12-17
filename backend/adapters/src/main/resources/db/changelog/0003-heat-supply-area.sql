--liquibase formatted sql

--changeset heatscout:0003-heat-supply-area
-- Heat supply area of one data version, stored in EPSG:4326 (ADR-0004, ADR-0005).
CREATE TABLE heat_supply_area (
    id              bigint GENERATED ALWAYS AS IDENTITY,
    data_version_id bigint                        NOT NULL,
    city            text                          NOT NULL,
    area_key        text                          NOT NULL,
    geom            geometry(MultiPolygon, 4326)  NOT NULL,
    CONSTRAINT heat_supply_area_pk PRIMARY KEY (id),
    CONSTRAINT heat_supply_area_data_version_fk
        FOREIGN KEY (data_version_id) REFERENCES data_version (id) ON DELETE CASCADE,
    CONSTRAINT heat_supply_area_city_check CHECK (city IN ('BERLIN', 'HAMBURG')),
    CONSTRAINT heat_supply_area_version_key_uk UNIQUE (data_version_id, area_key)
);

-- The unique constraint also serves lookups and cascades by data_version_id.
-- Spatial lookups and vector tiles (ADR-0006).
CREATE INDEX heat_supply_area_geom_idx ON heat_supply_area USING gist (geom);
--rollback DROP TABLE heat_supply_area;
