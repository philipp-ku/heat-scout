package de.heatscout.adapters.search.postgis;

import de.heatscout.domain.search.LocatedAddress;
import de.heatscout.usecases.search.NearestAddressDistance;
import de.heatscout.usecases.search.NearestAddresses;
import de.heatscout.usecases.shared.LookupLocation;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/** STUB (#123, test-writer): not implemented. */
public final class JdbcNearestAddresses implements NearestAddresses {

    public JdbcNearestAddresses(JdbcClient jdbcClient) {}

    @Override
    public Optional<LocatedAddress> nearest(LookupLocation location, NearestAddressDistance maximum) {
        throw new UnsupportedOperationException("stub of #123");
    }
}
