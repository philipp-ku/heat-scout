--liquibase formatted sql

--changeset heatscout:0006-address
-- Address index of one data version from the official address data (ADR-0003, US-201), point stored in
-- EPSG:4326 (ADR-0005). search_text holds the address normalised by AddressSearchText for the type-ahead search.
-- The rollback keeps pg_trgm on purpose, like 0001 keeps postgis: managed databases may provide it already,
-- and dropping it would remove objects that this changelog does not own.
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE address (
    id                  bigint GENERATED ALWAYS AS IDENTITY,
    data_version_id     bigint                 NOT NULL,
    city                text                   NOT NULL,
    source_key          text                   NOT NULL,
    street              text                   NOT NULL,
    house_number        integer                NOT NULL,
    house_number_suffix text,
    postcode            text                   NOT NULL,
    district            text                   NOT NULL,
    borough             text                   NOT NULL,
    search_text         text                   NOT NULL,
    geom                geometry(Point, 4326)  NOT NULL,
    CONSTRAINT address_pk PRIMARY KEY (id),
    CONSTRAINT address_data_version_fk
        FOREIGN KEY (data_version_id) REFERENCES data_version (id) ON DELETE CASCADE,
    CONSTRAINT address_city_check CHECK (city IN ('BERLIN', 'HAMBURG')),
    CONSTRAINT address_house_number_check CHECK (house_number > 0),
    CONSTRAINT address_version_source_key_uk UNIQUE (data_version_id, source_key)
);

-- The unique constraint also serves cascades by data_version_id.
-- Type-ahead search by trigram similarity on the normalised address (#71).
CREATE INDEX address_search_text_idx ON address USING gin (search_text gin_trgm_ops);
-- Postcodes of the active version for the coverage check (Q-023).
CREATE INDEX address_version_postcode_idx ON address (data_version_id, postcode);
--rollback DROP TABLE address;
