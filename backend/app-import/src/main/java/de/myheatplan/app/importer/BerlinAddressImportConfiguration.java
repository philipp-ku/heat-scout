package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.berlin.BerlinAddressSource;
import de.myheatplan.adapters.importing.berlin.BerlinWfsClient;
import de.myheatplan.adapters.importing.berlin.BerlinWfsSettings;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.usecases.importing.AddressStore;
import de.myheatplan.usecases.importing.ImportAddresses;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the import of the Berlin address index (DS-BER-02) into PostGIS (US-201, ADR-0003). */
@Configuration
@EnableConfigurationProperties(BerlinAddressWfsProperties.class)
public class BerlinAddressImportConfiguration {

    @Bean
    BerlinAddressSource berlinAddressSource(BerlinAddressWfsProperties properties, HttpClient httpClient) {
        BerlinWfsSettings settings =
                new BerlinWfsSettings(properties.baseUrl(), properties.pageSize(), properties.timeout());
        BerlinWfsClient client = new BerlinWfsClient(settings, httpClient, BerlinAddressSource.ADDRESS_KEY);
        WfsFeatureParser parser = new WfsFeatureParser(
                BerlinAddressSource.SOURCE_NAMESPACE,
                BerlinAddressSource.ADDRESS_KEY,
                BerlinAddressSource.GEOMETRY,
                BerlinAddressSource.SOURCE_SRID);
        return new BerlinAddressSource(client, parser);
    }

    @Bean
    ImportAddresses importBerlinAddresses(
            BerlinAddressSource source, AddressStore store, Clock clock, ImportPlausibilityProperties plausibility) {
        return new ImportAddresses(
                source,
                store,
                BerlinAddressSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.BERLIN_ADDRESSES));
    }
}
