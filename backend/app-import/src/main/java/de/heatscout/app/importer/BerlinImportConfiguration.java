package de.heatscout.app.importer;

import de.heatscout.adapters.importing.berlin.BerlinHeatSupplyAreaSource;
import de.heatscout.adapters.importing.berlin.BerlinSupplyValueMapper;
import de.heatscout.adapters.importing.berlin.BerlinWfsClient;
import de.heatscout.adapters.importing.berlin.BerlinWfsSettings;
import de.heatscout.adapters.importing.postgis.JdbcHeatSupplyAreaStore;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.usecases.importing.HeatSupplyAreaSource;
import de.heatscout.usecases.importing.HeatSupplyAreaStore;
import de.heatscout.usecases.importing.ImportHeatSupplyAreas;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** Wires the import of the Berlin heat plan (DS-BER-01) into PostGIS. */
@Configuration
@EnableConfigurationProperties(BerlinWfsProperties.class)
public class BerlinImportConfiguration {

    @Bean
    HttpClient httpClient(BerlinWfsProperties properties) {
        return HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    }

    @Bean
    BerlinWfsClient berlinWfsClient(BerlinWfsProperties properties, HttpClient httpClient) {
        BerlinWfsSettings settings =
                new BerlinWfsSettings(properties.baseUrl(), properties.pageSize(), properties.timeout());
        return new BerlinWfsClient(settings, httpClient);
    }

    @Bean
    WfsFeatureParser berlinWfsFeatureParser() {
        return new WfsFeatureParser(
                BerlinHeatSupplyAreaSource.SOURCE_NAMESPACE,
                BerlinHeatSupplyAreaSource.AREA_KEY,
                BerlinHeatSupplyAreaSource.GEOMETRY,
                BerlinHeatSupplyAreaSource.SOURCE_SRID);
    }

    @Bean
    BerlinSupplyValueMapper berlinSupplyValueMapper() {
        return new BerlinSupplyValueMapper();
    }

    @Bean
    BerlinHeatSupplyAreaSource berlinHeatSupplyAreaSource(
            BerlinWfsClient client, WfsFeatureParser parser, BerlinSupplyValueMapper mapper) {
        return new BerlinHeatSupplyAreaSource(client, parser, mapper);
    }

    @Bean
    JdbcHeatSupplyAreaStore heatSupplyAreaStore(JdbcClient jdbcClient, TransactionTemplate transactionTemplate) {
        return new JdbcHeatSupplyAreaStore(jdbcClient, transactionTemplate);
    }

    /** The import date of a data version is the calendar date in Berlin (US-105). */
    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Europe/Berlin"));
    }

    @Bean
    ImportHeatSupplyAreas importBerlinHeatSupplyAreas(
            HeatSupplyAreaSource source, HeatSupplyAreaStore store, Clock clock) {
        return new ImportHeatSupplyAreas(source, store, BerlinHeatSupplyAreaSource.DESCRIPTION, clock);
    }
}
