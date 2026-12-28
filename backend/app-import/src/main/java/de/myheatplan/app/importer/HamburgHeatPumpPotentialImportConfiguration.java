package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialSource;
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

/** Wires the import of the Hamburg heat pump potential (DS-HH-03) into PostGIS (US-301, ADR-0015). */
@Configuration
@EnableConfigurationProperties(HamburgHeatPumpPotentialWfsProperties.class)
public class HamburgHeatPumpPotentialImportConfiguration {

    @Bean
    HamburgHeatPumpPotentialSource hamburgHeatPumpPotentialSource(
            HamburgHeatPumpPotentialWfsProperties properties, HttpClient httpClient) {
        HamburgWfsSettings settings =
                new HamburgWfsSettings(properties.baseUrl(), properties.timeout(), properties.downloadDirectory());
        HamburgWfsClient groundSourceClient = new HamburgWfsClient(
                settings,
                httpClient,
                HamburgHeatPumpPotentialSource.GROUND_SOURCE_TYPE_NAME,
                HamburgHeatPumpPotentialSource.PROPERTY_NAMES);
        HamburgWfsClient airSourceClient = new HamburgWfsClient(
                settings,
                httpClient,
                HamburgHeatPumpPotentialSource.AIR_SOURCE_TYPE_NAME,
                HamburgHeatPumpPotentialSource.PROPERTY_NAMES);
        WfsFeatureParser parser = new WfsFeatureParser(
                HamburgHeatPumpPotentialSource.SOURCE_NAMESPACE,
                HamburgHeatPumpPotentialSource.AREA_KEY,
                HamburgHeatPumpPotentialSource.GEOMETRY,
                HamburgHeatPumpPotentialSource.SOURCE_SRID);
        return new HamburgHeatPumpPotentialSource(groundSourceClient, airSourceClient, parser);
    }

    @Bean
    ImportBuildingCheck importHamburgHeatPumpPotential(
            HamburgHeatPumpPotentialSource source,
            BuildingCheckStore store,
            Clock clock,
            ImportPlausibilityProperties plausibility) {
        return new ImportBuildingCheck(
                source,
                store,
                HamburgHeatPumpPotentialSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.HAMBURG_HEAT_PUMP_POTENTIAL));
    }
}
