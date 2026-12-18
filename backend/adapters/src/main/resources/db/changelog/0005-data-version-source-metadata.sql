--liquibase formatted sql

--changeset heatscout:0005-data-version-source-metadata
-- Snapshot of the source metadata of every data version (US-105): license, attribution text (NULL if
-- the license requires none) and the data date with its kind.
ALTER TABLE data_version
    ADD COLUMN license_id       text,
    ADD COLUMN license_name     text,
    ADD COLUMN license_url      text,
    ADD COLUMN attribution_text text,
    ADD COLUMN data_date        date,
    ADD COLUMN data_date_kind   text;

-- Only DS-BER-01 was imported before this changeset. The license values are those of
-- BerlinHeatSupplyAreaSource.DESCRIPTION (checked by DataVersionSourceMetadataBackfillTest); the
-- creation date in Berlin becomes the import date.
-- Versions of other sources must not exist yet: the NOT NULL below then fails on purpose.
UPDATE data_version
SET license_id     = 'dl-de/zero-2-0',
    license_name   = 'Datenlizenz Deutschland – Zero – Version 2.0',
    license_url    = 'https://www.govdata.de/dl-de/zero-2-0',
    data_date      = (created_at AT TIME ZONE 'Europe/Berlin')::date,
    data_date_kind = 'IMPORT_DATE'
WHERE source_id = 'DS-BER-01';

ALTER TABLE data_version
    ALTER COLUMN license_id SET NOT NULL,
    ALTER COLUMN license_name SET NOT NULL,
    ALTER COLUMN license_url SET NOT NULL,
    ALTER COLUMN data_date SET NOT NULL,
    ALTER COLUMN data_date_kind SET NOT NULL,
    ADD CONSTRAINT data_version_data_date_kind_check
        CHECK (data_date_kind IN ('IMPORT_DATE', 'REVISION_DATE'));
--rollback ALTER TABLE data_version DROP CONSTRAINT data_version_data_date_kind_check, DROP COLUMN license_id, DROP COLUMN license_name, DROP COLUMN license_url, DROP COLUMN attribution_text, DROP COLUMN data_date, DROP COLUMN data_date_kind;
