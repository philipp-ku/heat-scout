package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.berlin.BerlinBuildingSource;
import de.myheatplan.adapters.importing.berlin.BerlinBuildingValueMapper;
import de.myheatplan.adapters.importing.berlin.BerlinWfsClient;
import de.myheatplan.adapters.importing.berlin.BerlinWfsSettings;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.usecases.importing.BuildingCheckStore;
import de.myheatplan.usecases.importing.ImportBuildingCheck;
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
