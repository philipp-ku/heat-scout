--liquibase formatted sql

--changeset heatscout:0008-address-search-text-city
-- The search text of an address ends with the normalised display name of its city since #71 (decision 4 as
-- amended), so a query like "torstr 1 hamburg" matches by similarity. Existing rows get the city appended here and
-- equal AddressSearchText.of without a re-import; address_city_check allows only these two cities.
UPDATE address
SET search_text = search_text || CASE city WHEN 'BERLIN' THEN ' berlin' WHEN 'HAMBURG' THEN ' hamburg' END;
--rollback UPDATE address
--rollback SET search_text = CASE city
--rollback     WHEN 'BERLIN' THEN regexp_replace(search_text, ' berlin$', '')
--rollback     WHEN 'HAMBURG' THEN regexp_replace(search_text, ' hamburg$', '')
--rollback END;
