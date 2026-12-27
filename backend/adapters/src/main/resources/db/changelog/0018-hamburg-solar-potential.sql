--liquibase formatted sql

--changeset heatscout:0018-hamburg-solar-potential
-- Solar potential of the Hamburg buildings (DS-HH-06), which has no module count (US-306, ADR-0015). The power alone
-- says whether there is a suitable roof area; the area can be missing next to it, and a note says why. Stored Berlin
-- rows keep their other values.
ALTER TABLE solar_potential
    DROP CONSTRAINT solar_potential_capacity_complete_check,
    DROP CONSTRAINT solar_potential_module_count_check,
    DROP COLUMN module_count,
    ADD COLUMN note text,
    ADD CONSTRAINT solar_potential_area_needs_power_check
        CHECK (suitable_area_m2 IS NULL OR peak_power_kw IS NOT NULL),
    ADD CONSTRAINT solar_potential_note_check CHECK (note IN ('AREA_CONTRADICTS_POWER')),
    ADD CONSTRAINT solar_potential_contradicting_area_check
        CHECK (note IS DISTINCT FROM 'AREA_CONTRADICTS_POWER'
               OR (peak_power_kw IS NOT NULL AND suitable_area_m2 IS NULL));

-- The rollback fails on purpose if any solar potential with a power exists, because the old schema needs a module
-- count next to it, which is not guessed. Delete the versions of the solar potential before the rollback.
--rollback ALTER TABLE solar_potential DROP CONSTRAINT solar_potential_contradicting_area_check, DROP CONSTRAINT solar_potential_note_check, DROP CONSTRAINT solar_potential_area_needs_power_check, DROP COLUMN note, ADD COLUMN module_count integer, ADD CONSTRAINT solar_potential_capacity_complete_check CHECK (num_nulls(suitable_area_m2, module_count, peak_power_kw) IN (0, 3)), ADD CONSTRAINT solar_potential_module_count_check CHECK (module_count >= 0);
