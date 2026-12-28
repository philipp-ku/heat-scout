package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.hamburg.HamburgAddressSource;
import de.myheatplan.adapters.importing.hamburg.HamburgBoroughNames;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsClient;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsSettings;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.usecases.importing.AddressStore;
import de.myheatplan.usecases.importing.ImportAddresses;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the import of the Hamburg address index (DS-HH-05) into PostGIS (US-201, ADR-0003). */
@Configuration
@EnableConfigurationProperties(HamburgAddressWfsProperties.class)
public class HamburgAddressImportConfiguration {

    @Bean
    HamburgAddressSource hamburgAddressSource(HamburgAddressWfsProperties properties, HttpClient httpClient) {
        HamburgWfsSettings settings =
                new HamburgWfsSettings(properties.baseUrl(), properties.timeout(), properties.downloadDirectory());
        HamburgWfsClient addressClient = new HamburgWfsClient(
                settings, httpClient, HamburgAddressSource.TYPE_NAME, HamburgAddressSource.PROPERTY_NAMES);
        HamburgWfsClient boroughClient = new HamburgWfsClient(
                settings, httpClient, HamburgBoroughNames.TYPE_NAME, HamburgBoroughNames.PROPERTY_NAMES);
        WfsFeatureParser parser = new WfsFeatureParser(
                HamburgAddressSource.SOURCE_NAMESPACE,
                HamburgAddressSource.ADDRESS_KEY,
                HamburgAddressSource.GEOMETRY,
                HamburgAddressSource.SOURCE_SRID);
        return new HamburgAddressSource(
                addressClient, parser, new HamburgBoroughNames(boroughClient), properties.batchSize());
    }

    @Bean
    ImportAddresses importHamburgAddresses(
            HamburgAddressSource source, AddressStore store, Clock clock, ImportPlausibilityProperties plausibility) {
        return new ImportAddresses(
                source,
                store,
                HamburgAddressSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.HAMBURG_ADDRESSES));
    }
}
