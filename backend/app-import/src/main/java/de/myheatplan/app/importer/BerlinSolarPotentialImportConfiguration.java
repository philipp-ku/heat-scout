package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialSource;
import de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialValueMapper;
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

/** Wires the import of the solar potential of the Berlin buildings (DS-BER-04) into PostGIS (US-306, ADR-0015). */
@Configuration
@EnableConfigurationProperties(BerlinSolarPotentialWfsProperties.class)
public class BerlinSolarPotentialImportConfiguration {

    @Bean
    BerlinSolarPotentialSource berlinSolarPotentialSource(
            BerlinSolarPotentialWfsProperties properties, HttpClient httpClient) {
        BerlinWfsSettings settings =
                new BerlinWfsSettings(properties.baseUrl(), properties.pageSize(), properties.timeout());
        BerlinWfsClient client = new BerlinWfsClient(settings, httpClient, BerlinSolarPotentialSource.AREA_KEY);
        WfsFeatureParser parser = new WfsFeatureParser(
                BerlinSolarPotentialSource.SOURCE_NAMESPACE,
                BerlinSolarPotentialSource.AREA_KEY,
                BerlinSolarPotentialSource.GEOMETRY,
                BerlinSolarPotentialSource.SOURCE_SRID);
        return new BerlinSolarPotentialSource(client, parser, new BerlinSolarPotentialValueMapper());
    }

    @Bean
    ImportBuildingCheck importBerlinSolarPotential(
            BerlinSolarPotentialSource source,
            BuildingCheckStore store,
            Clock clock,
            ImportPlausibilityProperties plausibility) {
        return new ImportBuildingCheck(
                source,
                store,
                BerlinSolarPotentialSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.BERLIN_SOLAR_POTENTIAL));
    }
}
