package de.myheatplan.adapters.search.postgis;

import de.myheatplan.usecases.search.CoveredPostcodes;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Knows the postcodes of the active address versions in PostGIS (Q-023, US-204). The covered postcodes come from the
 * address index itself, through the index on data version and postcode.
 */
public final class JdbcCoveredPostcodes implements CoveredPostcodes {

    private static final String COVERED = """
            SELECT DISTINCT a.postcode
            FROM address a
            JOIN data_version v ON v.id = a.data_version_id AND v.status = 'ACTIVE'
            WHERE a.postcode IN (:postcodes)
            """;

    private final JdbcClient jdbcClient;

    public JdbcCoveredPostcodes(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Set<String> uncovered(Set<String> postcodes) {
        if (postcodes.isEmpty()) {
            return Set.of();
        }
        Set<String> uncovered = new HashSet<>(postcodes);
        uncovered.removeAll(covered(postcodes));
        return Set.copyOf(uncovered);
    }

    private List<String> covered(Set<String> postcodes) {
        return jdbcClient
                .sql(COVERED)
                .param("postcodes", List.copyOf(postcodes))
                .query(String.class)
                .list();
    }
}
