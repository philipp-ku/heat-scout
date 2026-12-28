package de.myheatplan.adapters.search.postgis;

import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.address.AddressSearchText;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import javax.sql.DataSource;

/**
 * Test support: writes addresses of the address index into the MyHeatPlan schema through plain JDBC (#71). The search
 * text is {@link AddressSearchText#of(Address)}, as the import writes it, without the city name (#71, decision 4 as
 * changed on 2026-12-22: the city is a filter column, not part of the search text); the point is given in EPSG:4326, so the
 * expected location of a found address is known exactly. Data versions are written through
 * {@link HeatSupplyAreaFixtures}, because both share the table {@code data_version}. Not production code.
 */
public final class AddressFixtures {

    private static final String INSERT_ADDRESS = """
            INSERT INTO address (data_version_id, city, source_key, street, house_number, house_number_suffix,
                                 postcode, district, borough, search_text, geom)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326))
            """;

    private final DataSource dataSource;
    private final HeatSupplyAreaFixtures versions;

    public AddressFixtures(DataSource dataSource) {
        this.dataSource = dataSource;
        this.versions = new HeatSupplyAreaFixtures(dataSource);
    }

    /** Deletes all data versions with their addresses, areas and statements. */
    public void deleteAll() {
        versions.deleteAll();
    }

    /** Inserts an address data version of the given source with status {@code IMPORTING}, {@code ACTIVE}, … */
    public long insertVersion(String sourceId, String status) {
        return versions.insertVersion(sourceId, "ADDRESSES", status);
    }

    /** Changes the status of a data version, e.g. to switch the active version. */
    public void setStatus(long versionId, String status) {
        versions.setStatus(versionId, status);
    }

    /** Inserts a new data version with the given status and the addresses; returns the version id. */
    public long insertVersionWith(String sourceId, String status, List<LocatedAddress> addresses) {
        long versionId = insertVersion(sourceId, status);
        insertAddresses(versionId, addresses);
        return versionId;
    }

    /** Inserts the addresses into the given version. */
    public void insertAddresses(long versionId, List<LocatedAddress> addresses) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(INSERT_ADDRESS)) {
            for (LocatedAddress located : addresses) {
                Address address = located.address();
                statement.setLong(1, versionId);
                statement.setString(2, address.city().name());
                statement.setString(3, address.sourceKey());
                statement.setString(4, address.street());
                statement.setInt(5, address.houseNumber());
                if (address.houseNumberSuffix().isPresent()) {
                    statement.setString(6, address.houseNumberSuffix().get());
                } else {
                    statement.setNull(6, Types.VARCHAR);
                }
                statement.setString(7, address.postcode());
                statement.setString(8, address.district());
                statement.setString(9, address.borough());
                statement.setString(10, AddressSearchText.of(address));
                statement.setDouble(11, located.longitude());
                statement.setDouble(12, located.latitude());
                statement.addBatch();
            }
            statement.executeBatch();
        } catch (SQLException e) {
            throw new IllegalStateException("could not insert addresses into data version " + versionId, e);
        }
    }

    /** An address with its point in EPSG:4326, in GeoJSON order. */
    public record LocatedAddress(Address address, double longitude, double latitude) {}
}
