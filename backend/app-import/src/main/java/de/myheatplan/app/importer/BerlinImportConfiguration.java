package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.berlin.BerlinHeatSupplyAreaSource;
import de.myheatplan.adapters.importing.berlin.BerlinSupplyValueMapper;
import de.myheatplan.adapters.importing.berlin.BerlinWfsClient;
import de.myheatplan.adapters.importing.berlin.BerlinWfsSettings;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.usecases.importing.HeatSupplyAreaStore;
import de.myheatplan.usecases.importing.ImportHeatSupplyAreas;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the import of the Berlin heat plan (DS-BER-01) into PostGIS. */
@Configuration
@EnableConfigurationProperties(BerlinWfsProperties.class)
public class BerlinImportConfiguration {

    @Bean
    BerlinWfsClient berlinWfsClient(BerlinWfsProperties properties, HttpClient httpClient) {
        BerlinWfsSettings settings =
                new BerlinWfsSettings(properties.baseUrl(), properties.pageSize(), properties.timeout());
        return new BerlinWfsClient(settings, httpClient);
    }

    @Bean
    BerlinHeatSupplyAreaSource berlinHeatSupplyAreaSource(BerlinWfsClient client) {
        WfsFeatureParser parser = new WfsFeatureParser(
                BerlinHeatSupplyAreaSource.SOURCE_NAMESPACE,
                BerlinHeatSupplyAreaSource.AREA_KEY,
                BerlinHeatSupplyAreaSource.GEOMETRY,
                BerlinHeatSupplyAreaSource.SOURCE_SRID);
        return new BerlinHeatSupplyAreaSource(client, parser, new BerlinSupplyValueMapper());
    }

    @Bean
    ImportHeatSupplyAreas importBerlinHeatSupplyAreas(
            BerlinHeatSupplyAreaSource source,
            HeatSupplyAreaStore store,
            Clock clock,
            ImportPlausibilityProperties plausibility) {
        return new ImportHeatSupplyAreas(
                source,
                store,
                BerlinHeatSupplyAreaSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.BERLIN));
    }
}
