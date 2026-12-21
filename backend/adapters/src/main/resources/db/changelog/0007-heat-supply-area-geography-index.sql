--liquibase formatted sql

--changeset heatscout:0007-heat-supply-area-geography-index
-- Metric distances of the heat supply area lookup with ST_DWithin on geography (#72, ADR-0005, Q-005).
CREATE INDEX heat_supply_area_geog_idx ON heat_supply_area USING gist ((geom::geography));
--rollback DROP INDEX heat_supply_area_geog_idx;
