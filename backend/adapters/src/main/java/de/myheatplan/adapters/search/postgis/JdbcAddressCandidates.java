package de.myheatplan.adapters.search.postgis;

import de.myheatplan.domain.search.AddressMatch;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.search.AddressCandidates;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Finds addresses of the active address versions by trigram similarity in PostGIS (#71 decision 1, ADR-0003). The
 * operator {@code <<%} uses the trigram index of the search text; its threshold is set for the current transaction
 * only, so a pooled connection keeps no setting of an earlier search. The cities filter the candidates before the
 * limit; an empty set means all cities.
 *
 * <p>Addresses that contain every word of the text come first (#84): words that are far apart in the search text lower
 * the similarity, so an exact address could otherwise fall behind the limit. Among equally similar addresses those that
 * start with the text come first, because "Berliner Straße 41" also contains every word of "Straße 41 41". This only
 * decides which candidates are returned; whether one of them is a match is decided in the domain.
 */
public final class JdbcAddressCandidates implements AddressCandidates {

    private static final String SET_THRESHOLD =
            "SELECT set_config('pg_trgm.strict_word_similarity_threshold', :threshold, true)";

    private static final String CANDIDATES = """
            SELECT a.city, a.source_key, a.street, a.house_number, a.house_number_suffix, a.postcode,
                   a.district, a.borough, ST_X(a.geom) AS longitude, ST_Y(a.geom) AS latitude,
                   strict_word_similarity(:text, a.search_text) AS similarity
            FROM address a
            JOIN data_version v ON v.id = a.data_version_id AND v.status = 'ACTIVE'
            WHERE :text <<% a.search_text AND a.city IN (:cities)
            ORDER BY string_to_array(a.search_text, ' ') @> string_to_array(:text, ' ') DESC, similarity DESC,
                     starts_with(a.search_text || ' ', :text || ' ') DESC,
                     a.street, a.house_number, a.house_number_suffix NULLS FIRST, a.postcode
            LIMIT :limit
            """;

    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;

    public JdbcAddressCandidates(JdbcClient jdbcClient, TransactionTemplate transactionTemplate) {
        this.jdbcClient = jdbcClient;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public List<AddressMatch> search(String text, Set<City> cities, double similarityThreshold, int limit) {
        return transactionTemplate.execute(status -> {
            jdbcClient
                    .sql(SET_THRESHOLD)
                    .param("threshold", Double.toString(similarityThreshold))
                    .query(String.class)
                    .single();
            return jdbcClient
                    .sql(CANDIDATES)
                    .param("text", text)
                    .param("cities", cityNames(cities))
                    .param("limit", limit)
                    .query((resultSet, rowNumber) -> toMatch(resultSet))
                    .list();
        });
    }

    private static List<String> cityNames(Set<City> cities) {
        Set<City> filter = cities.isEmpty() ? EnumSet.allOf(City.class) : cities;
        return filter.stream().map(City::name).toList();
    }

    private static AddressMatch toMatch(ResultSet row) throws SQLException {
        return new AddressMatch(toAddress(row), toLocation(row), row.getDouble("similarity"));
    }

    /** Maps the address columns of a row; shared with {@link JdbcNearestAddresses}. */
    static Address toAddress(ResultSet row) throws SQLException {
        return new Address(
                City.valueOf(row.getString("city")),
                row.getString("source_key"),
                row.getString("street"),
                row.getInt("house_number"),
                Optional.ofNullable(row.getString("house_number_suffix")),
                row.getString("postcode"),
                row.getString("district"),
                row.getString("borough"));
    }

    /** Maps the columns {@code longitude} and {@code latitude} of a row; shared with {@link JdbcNearestAddresses}. */
    static Wgs84Point toLocation(ResultSet row) throws SQLException {
        return new Wgs84Point(row.getDouble("longitude"), row.getDouble("latitude"));
    }
}
