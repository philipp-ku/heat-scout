--liquibase formatted sql

--changeset heatscout:0010-address-geography-index
-- Nearest address to a point within a metric distance with ST_DWithin on geography (#123, ADR-0005, US-206).
CREATE INDEX address_geog_idx ON address USING gist ((geom::geography));
--rollback DROP INDEX address_geog_idx;
