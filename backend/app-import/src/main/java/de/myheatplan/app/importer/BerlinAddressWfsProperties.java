package de.myheatplan.app.importer;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings of the Berlin address WFS (DS-BER-02); the defaults live in {@code application.yml}.
 *
 * @param baseUrl service endpoint
 * @param pageSize number of features requested per page
 * @param timeout timeout of each single request
 */
@ConfigurationProperties("myheatplan.import.berlin-addresses.wfs")
public record BerlinAddressWfsProperties(URI baseUrl, int pageSize, Duration timeout) {}
