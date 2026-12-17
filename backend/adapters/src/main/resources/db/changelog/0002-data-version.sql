--liquibase formatted sql

--changeset heatscout:0002-data-version
-- One import run of one data source; areas belong to exactly one version.
CREATE TABLE data_version (
    id           bigint GENERATED ALWAYS AS IDENTITY,
    source_id    text        NOT NULL,
    status       text        NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    activated_at timestamptz,
    CONSTRAINT data_version_pk PRIMARY KEY (id),
    CONSTRAINT data_version_status_check
        CHECK (status IN ('IMPORTING', 'ACTIVE', 'SUPERSEDED', 'FAILED'))
);

-- At most one active version per data source.
CREATE UNIQUE INDEX data_version_active_source_uk
    ON data_version (source_id)
    WHERE status = 'ACTIVE';
--rollback DROP TABLE data_version;
