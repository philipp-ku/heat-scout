package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.hamburg.HamburgHeatSupplyAreaSource;
import de.myheatplan.adapters.importing.hamburg.HamburgTargetScenarioMapper;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsClient;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsSettings;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.usecases.importing.HeatSupplyAreaStore;
import de.myheatplan.usecases.importing.ImportHeatSupplyAreas;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the import of the Hamburg target scenario (DS-HH-04) into PostGIS. */
@Configuration
@EnableConfigurationProperties(HamburgWfsProperties.class)
public class HamburgImportConfiguration {

    @Bean
    HamburgWfsClient hamburgWfsClient(HamburgWfsProperties properties, HttpClient httpClient) {
        HamburgWfsSettings settings =
                new HamburgWfsSettings(properties.baseUrl(), properties.timeout(), properties.downloadDirectory());
        return new HamburgWfsClient(settings, httpClient);
    }

    @Bean
    HamburgHeatSupplyAreaSource hamburgHeatSupplyAreaSource(HamburgWfsClient client) {
        WfsFeatureParser parser = new WfsFeatureParser(
                HamburgHeatSupplyAreaSource.SOURCE_NAMESPACE,
                HamburgHeatSupplyAreaSource.AREA_KEY,
                HamburgHeatSupplyAreaSource.GEOMETRY,
                HamburgHeatSupplyAreaSource.SOURCE_SRID);
        return new HamburgHeatSupplyAreaSource(client, parser, new HamburgTargetScenarioMapper());
    }

    @Bean
    ImportHeatSupplyAreas importHamburgHeatSupplyAreas(
            HamburgHeatSupplyAreaSource source,
            HeatSupplyAreaStore store,
            Clock clock,
            ImportPlausibilityProperties plausibility) {
        return new ImportHeatSupplyAreas(
                source,
                store,
                HamburgHeatSupplyAreaSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.HAMBURG));
    }
}
