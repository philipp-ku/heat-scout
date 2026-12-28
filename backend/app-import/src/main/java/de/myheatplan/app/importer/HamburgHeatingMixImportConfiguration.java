package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixSource;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsClient;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsSettings;
import de.myheatplan.adapters.importing.hamburg.ShareSumTolerance;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.usecases.importing.BuildingCheckStore;
import de.myheatplan.usecases.importing.ImportBuildingCheck;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the import of the Hamburg heating mix (DS-HH-01) into PostGIS (US-304, ADR-0015). */
@Configuration
@EnableConfigurationProperties({HamburgHeatingMixProperties.class, HamburgHeatingMixWfsProperties.class})
public class HamburgHeatingMixImportConfiguration {

    @Bean
    HamburgHeatingMixSource hamburgHeatingMixSource(
            HamburgHeatingMixProperties properties, HamburgHeatingMixWfsProperties wfs, HttpClient httpClient) {
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(wfs.baseUrl(), wfs.timeout(), wfs.downloadDirectory()),
                httpClient,
                HamburgHeatingMixSource.TYPE_NAME,
                HamburgHeatingMixSource.PROPERTY_NAMES);
        WfsFeatureParser parser = new WfsFeatureParser(
                HamburgHeatingMixSource.SOURCE_NAMESPACE,
                HamburgHeatingMixSource.AREA_KEY,
                HamburgHeatingMixSource.GEOMETRY,
                HamburgHeatingMixSource.SOURCE_SRID);
        return new HamburgHeatingMixSource(client, parser, new ShareSumTolerance(properties.shareSumTolerance()));
    }

    @Bean
    ImportBuildingCheck importHamburgHeatingMix(
            HamburgHeatingMixSource source,
            BuildingCheckStore store,
            Clock clock,
            ImportPlausibilityProperties plausibility) {
        return new ImportBuildingCheck(
                source,
                store,
                HamburgHeatingMixSource.DESCRIPTION,
                clock,
                plausibility.maxAreaDropFor(ImportSourceNames.HAMBURG_HEATING_MIX));
    }
}
