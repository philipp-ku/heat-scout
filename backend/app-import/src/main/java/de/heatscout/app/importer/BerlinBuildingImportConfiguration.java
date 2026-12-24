package de.heatscout.app.importer;

import de.heatscout.adapters.importing.berlin.BerlinBuildingSource;
import de.heatscout.adapters.importing.berlin.BerlinBuildingValueMapper;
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

/** Wires the import of the Berlin building type and age (DS-BER-01) into PostGIS (US-302, ADR-0015). */
@Configuration
@EnableConfigurationProperties(BerlinBuildingWfsProperties.class)
public class BerlinBuildingImportConfiguration {

    @Bean
    BerlinBuildingSource berlinBuildingSource(BerlinBuildingWfsProperties properties, HttpClient httpClient) {
        BerlinWfsSettings settings =
                new BerlinWfsSettings(properties.baseUrl(), properties.pageSize(), properties.timeout());
        BerlinWfsClient client = new BerlinWfsClient(settings, httpClient, BerlinBuildingSource.AREA_KEY);
        WfsFeatureParser parser = new WfsFeatureParser(
                BerlinBuildingSource.SOURCE_NAMESPACE,
                BerlinBuildingSource.AREA_KEY,
                BerlinBuildingSource.GEOMETRY,
                BerlinBuildingSource.SOURCE_SRID);
        return new BerlinBuildingSource(client, parser, new BerlinBuildingValueMapper());
    }

    @Bean
    ImportBuildingCheck importBerlinBuildings(
            BerlinBuildingSource source,
            BuildingCheckStore store,
            Clock clock,
            ImportPlausibilityProperties plausibility) {
        return new ImportBuildingCheck(
                source,
                store,
                BerlinBuildingSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.BERLIN_BUILDINGS));
    }
}
