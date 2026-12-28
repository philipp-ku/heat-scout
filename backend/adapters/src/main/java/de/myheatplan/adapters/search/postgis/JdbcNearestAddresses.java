package de.myheatplan.adapters.search.postgis;

import de.myheatplan.domain.search.LocatedAddress;
import de.myheatplan.usecases.search.NearestAddressDistance;
import de.myheatplan.usecases.search.NearestAddresses;
import de.myheatplan.usecases.shared.LookupLocation;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Finds the nearest address of the active address versions in PostGIS (US-206, ADR-0003, ADR-0005). Distances are
 * metres on the spheroid (geography); the filter by the maximum distance uses the geography index. The order uses
 * {@code ST_Distance}, because the operator {@code <->} measures on a sphere. Addresses at the same distance have a
 * fixed order down to the source key, so the result is always the same.
 */
public final class JdbcNearestAddresses implements NearestAddresses {

    private static final String NEAREST = """
            WITH location AS (SELECT ST_GeomFromWKB(:wkb, 4326)::geography AS geog)
            SELECT a.city, a.source_key, a.street, a.house_number, a.house_number_suffix, a.postcode,
                   a.district, a.borough, ST_X(a.geom) AS longitude, ST_Y(a.geom) AS latitude
            FROM address a
            JOIN data_version v ON v.id = a.data_version_id AND v.status = 'ACTIVE'
            CROSS JOIN location l
            WHERE ST_DWithin(a.geom::geography, l.geog, :maximumMetres)
            ORDER BY ST_Distance(a.geom::geography, l.geog),
                     a.street, a.house_number, a.house_number_suffix NULLS FIRST, a.postcode, a.source_key
            LIMIT 1
            """;

    private final JdbcClient jdbcClient;

    public JdbcNearestAddresses(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<LocatedAddress> nearest(LookupLocation location, NearestAddressDistance maximum) {
        return jdbcClient
                .sql(NEAREST)
                .param("wkb", location.wkb())
                .param("maximumMetres", maximum.metres())
                .query((resultSet, rowNumber) -> toLocatedAddress(resultSet))
                .optional();
    }

    private static LocatedAddress toLocatedAddress(ResultSet row) throws SQLException {
        return new LocatedAddress(JdbcAddressCandidates.toAddress(row), JdbcAddressCandidates.toLocation(row));
    }
}
