package de.heatscout.app.importer;

import de.heatscout.adapters.importing.berlin.BerlinGroundSourceYieldSource;
import de.heatscout.adapters.importing.berlin.BerlinGroundSourceYieldValueMapper;
import de.heatscout.adapters.importing.berlin.BerlinWfsClient;
import de.heatscout.adapters.importing.berlin.BerlinWfsSettings;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.usecases.importing.BuildingCheckStore;
import de.heatscout.usecases.importing.ImportBuildingCheck;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the import of the Berlin ground-source yield (DS-BER-05) into PostGIS (US-307, ADR-0015). */
@Configuration
@EnableConfigurationProperties(BerlinGroundSourceYieldWfsProperties.class)
public class BerlinGroundSourceYieldImportConfiguration {

    @Bean
    BerlinGroundSourceYieldSource berlinGroundSourceYieldSource(
            BerlinGroundSourceYieldWfsProperties properties, HttpClient httpClient) {
        BerlinWfsSettings settings =
                new BerlinWfsSettings(properties.baseUrl(), properties.pageSize(), properties.timeout());
        BerlinWfsClient client = new BerlinWfsClient(settings, httpClient, BerlinGroundSourceYieldSource.AREA_KEY);
        WfsFeatureParser parser = new WfsFeatureParser(
                BerlinGroundSourceYieldSource.SOURCE_NAMESPACE,
                BerlinGroundSourceYieldSource.AREA_KEY,
                BerlinGroundSourceYieldSource.GEOMETRY,
                BerlinGroundSourceYieldSource.SOURCE_SRID);
        return new BerlinGroundSourceYieldSource(client, parser, new BerlinGroundSourceYieldValueMapper());
    }

    @Bean
    ImportBuildingCheck importBerlinGroundSourceYield(
            BerlinGroundSourceYieldSource source,
            BuildingCheckStore store,
            Clock clock,
            ImportPlausibilityProperties plausibility) {
        return new ImportBuildingCheck(
                source,
                store,
                BerlinGroundSourceYieldSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.BERLIN_GROUND_SOURCE_YIELD));
    }
}
