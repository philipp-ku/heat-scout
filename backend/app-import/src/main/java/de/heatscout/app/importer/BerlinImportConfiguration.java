package de.heatscout.app.importer;

import de.heatscout.adapters.importing.berlin.BerlinHeatSupplyAreaSource;
import de.heatscout.adapters.importing.berlin.BerlinSupplyValueMapper;
import de.heatscout.adapters.importing.berlin.BerlinWfsClient;
import de.heatscout.adapters.importing.berlin.BerlinWfsSettings;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.usecases.importing.HeatSupplyAreaStore;
import de.heatscout.usecases.importing.ImportHeatSupplyAreas;
import de.heatscout.usecases.importing.MaxAreaDrop;
import java.net.http.HttpClient;
import java.time.Clock;
import java.util.Objects;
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
        Integer maxAreaDropPercent = Objects.requireNonNull(
                plausibility.maxAreaDropPercent().get(ImportSourceNames.BERLIN),
                "heatscout.import.max-area-drop-percent.berlin must be set");
        return new ImportHeatSupplyAreas(
                source, store, BerlinHeatSupplyAreaSource.DESCRIPTION, clock, new MaxAreaDrop(maxAreaDropPercent));
    }
}
