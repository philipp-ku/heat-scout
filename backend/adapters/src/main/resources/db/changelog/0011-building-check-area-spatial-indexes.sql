--liquibase formatted sql

--changeset heatscout:0011-building-check-area-spatial-indexes
-- Building check lookup (#104, ADR-0015): areas that contain the location use the index on the geometry,
-- metric distances with ST_DWithin the one on the geography (ADR-0005). The lookup needs both.
CREATE INDEX building_check_area_geom_idx ON building_check_area USING gist (geom);
CREATE INDEX building_check_area_geog_idx ON building_check_area USING gist ((geom::geography));
--rollback DROP INDEX building_check_area_geog_idx;
--rollback DROP INDEX building_check_area_geom_idx;
