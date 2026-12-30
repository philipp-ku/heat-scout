package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.hamburg.HamburgRoofSideMapper;
import de.myheatplan.adapters.importing.hamburg.HamburgRoofSides;
import de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialSource;
import de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialValueMapper;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsClient;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsSettings;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.usecases.importing.BuildingCheckStore;
import de.myheatplan.usecases.importing.ImportBuildingCheck;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the import of the solar potential of the Hamburg buildings (DS-HH-06) into PostGIS (US-306, US-308, ADR-0015). */
@Configuration
@EnableConfigurationProperties(HamburgSolarPotentialWfsProperties.class)
public class HamburgSolarPotentialImportConfiguration {

    @Bean
    HamburgSolarPotentialSource hamburgSolarPotentialSource(
            HamburgSolarPotentialWfsProperties properties, HttpClient httpClient) {
        HamburgWfsSettings settings =
                new HamburgWfsSettings(properties.baseUrl(), properties.timeout(), properties.downloadDirectory());
        HamburgWfsClient buildingClient = new HamburgWfsClient(
                settings,
                httpClient,
                HamburgSolarPotentialSource.TYPE_NAME,
                HamburgSolarPotentialSource.PROPERTY_NAMES);
        HamburgWfsClient roofSideClient =
                new HamburgWfsClient(settings, httpClient, HamburgRoofSides.TYPE_NAME, HamburgRoofSides.PROPERTY_NAMES);
        WfsFeatureParser parser = new WfsFeatureParser(
                HamburgSolarPotentialSource.SOURCE_NAMESPACE,
                HamburgSolarPotentialSource.AREA_KEY,
                HamburgSolarPotentialSource.GEOMETRY,
                HamburgSolarPotentialSource.SOURCE_SRID);
        return new HamburgSolarPotentialSource(
                buildingClient,
                parser,
                new HamburgSolarPotentialValueMapper(),
                properties.batchSize(),
                new HamburgRoofSides(roofSideClient, parser, new HamburgRoofSideMapper()));
    }

    @Bean
    ImportBuildingCheck importHamburgSolarPotential(
            HamburgSolarPotentialSource source,
            BuildingCheckStore store,
            Clock clock,
            ImportPlausibilityProperties plausibility) {
        return new ImportBuildingCheck(
                source,
                store,
                HamburgSolarPotentialSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.HAMBURG_SOLAR_POTENTIAL));
    }
}
