--liquibase formatted sql

--changeset heatscout:0013-berlin-heat-plan-license
-- The provider of the Berlin heat plan states CC BY 4.0 with a required credit, not dl-de/zero-2-0 (#130, US-105).
-- Corrects the versions of both data sets in every status; the values are those of docs/data-sources.md.
UPDATE data_version
SET license_id       = 'cc-by/4.0',
    license_name     = 'Creative Commons Namensnennung 4.0 International Public License',
    license_url      = 'https://creativecommons.org/licenses/by/4.0/legalcode.de',
    attribution_text = 'Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz, restliche Daten: Geoportal / Wärmeplanung'
WHERE source_id = 'DS-BER-01';
--rollback UPDATE data_version SET license_id = 'dl-de/zero-2-0', license_name = 'Datenlizenz Deutschland – Zero – Version 2.0', license_url = 'https://www.govdata.de/dl-de/zero-2-0', attribution_text = NULL WHERE source_id = 'DS-BER-01';
