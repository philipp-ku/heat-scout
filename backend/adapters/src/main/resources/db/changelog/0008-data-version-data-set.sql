--liquibase formatted sql

--changeset heatscout:0008-data-version-data-set
-- A source can provide several data sets, each with its own active version (ADR-0015).
ALTER TABLE data_version ADD COLUMN data_set text;

-- Only these four sources were imported before this changeset, each with one data set.
-- Versions of other sources must not exist yet: the NOT NULL below then fails on purpose.
UPDATE data_version SET data_set = 'HEAT_SUPPLY_AREAS' WHERE source_id IN ('DS-BER-01', 'DS-HH-04');
UPDATE data_version SET data_set = 'ADDRESSES' WHERE source_id IN ('DS-BER-02', 'DS-HH-05');

ALTER TABLE data_version
    ALTER COLUMN data_set SET NOT NULL,
    ADD CONSTRAINT data_version_data_set_check
        CHECK (data_set IN ('HEAT_SUPPLY_AREAS', 'ADDRESSES'));

-- At most one active version per data set of a source.
DROP INDEX data_version_active_source_uk;
CREATE UNIQUE INDEX data_version_active_data_set_uk
    ON data_version (source_id, data_set)
    WHERE status = 'ACTIVE';

-- The rollback restores the old index first: it fails on purpose if two data sets of one source are
-- active, because the old schema cannot represent that.
--rollback CREATE UNIQUE INDEX data_version_active_source_uk ON data_version (source_id) WHERE status = 'ACTIVE';
--rollback DROP INDEX data_version_active_data_set_uk;
--rollback ALTER TABLE data_version DROP CONSTRAINT data_version_data_set_check, DROP COLUMN data_set;
