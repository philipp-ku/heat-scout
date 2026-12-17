--liquibase formatted sql

--changeset heatscout:0001-postgis-extension
-- Geometry types and spatial indexes for heat supply areas (ADR-0005).
CREATE EXTENSION IF NOT EXISTS postgis;
-- The rollback keeps the extension on purpose: the postgis/postgis image and
-- managed databases may provide it before this changeset runs, and dropping it
-- would remove objects that this changelog does not own.
--rollback empty
