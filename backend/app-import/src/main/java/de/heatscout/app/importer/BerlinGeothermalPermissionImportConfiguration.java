package de.heatscout.app.importer;

import de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionSource;
import de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionValueMapper;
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

/** Wires the import of the Berlin geothermal permission (DS-BER-03) into PostGIS (US-305, ADR-0015). */
@Configuration
@EnableConfigurationProperties(BerlinGeothermalPermissionWfsProperties.class)
public class BerlinGeothermalPermissionImportConfiguration {

    @Bean
    BerlinGeothermalPermissionSource berlinGeothermalPermissionSource(
            BerlinGeothermalPermissionWfsProperties properties, HttpClient httpClient) {
        BerlinWfsSettings settings =
                new BerlinWfsSettings(properties.baseUrl(), properties.pageSize(), properties.timeout());
        BerlinWfsClient client = new BerlinWfsClient(settings, httpClient, BerlinGeothermalPermissionSource.AREA_KEY);
        WfsFeatureParser parser = new WfsFeatureParser(
                BerlinGeothermalPermissionSource.SOURCE_NAMESPACE,
                BerlinGeothermalPermissionSource.AREA_KEY,
                BerlinGeothermalPermissionSource.GEOMETRY,
                BerlinGeothermalPermissionSource.SOURCE_SRID);
        return new BerlinGeothermalPermissionSource(client, parser, new BerlinGeothermalPermissionValueMapper());
    }

    @Bean
    ImportBuildingCheck importBerlinGeothermalPermission(
            BerlinGeothermalPermissionSource source,
            BuildingCheckStore store,
            Clock clock,
            ImportPlausibilityProperties plausibility) {
        return new ImportBuildingCheck(
                source,
                store,
                BerlinGeothermalPermissionSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.BERLIN_GEOTHERMAL_PERMISSION));
    }
}
