package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.postgis.JdbcAddressStore;
import de.myheatplan.adapters.importing.postgis.JdbcBuildingCheckStore;
import de.myheatplan.adapters.importing.postgis.JdbcHeatSupplyAreaStore;
import de.myheatplan.usecases.importing.ImportAddresses;
import de.myheatplan.usecases.importing.ImportBuildingCheck;
import de.myheatplan.usecases.importing.ImportHeatSupplyAreas;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** Wires what the imports of all sources share and the selection of the one source a run imports. */
@Configuration
@EnableConfigurationProperties(ImportPlausibilityProperties.class)
public class ImportConfiguration {

    /** Connect timeout of all WFS; the request timeouts are configured per source. */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(30);

    @Bean
    HttpClient httpClient() {
        return HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
    }

    @Bean
    JdbcHeatSupplyAreaStore heatSupplyAreaStore(
            JdbcClient jdbcClient, TransactionTemplate transactionTemplate, DataSource dataSource) {
        return new JdbcHeatSupplyAreaStore(jdbcClient, transactionTemplate, dataSource);
    }

    @Bean
    JdbcAddressStore addressStore(
            JdbcClient jdbcClient, TransactionTemplate transactionTemplate, DataSource dataSource) {
        return new JdbcAddressStore(jdbcClient, transactionTemplate, dataSource);
    }

    @Bean
    JdbcBuildingCheckStore buildingCheckStore(
            JdbcClient jdbcClient, TransactionTemplate transactionTemplate, DataSource dataSource) {
        return new JdbcBuildingCheckStore(jdbcClient, transactionTemplate, dataSource);
    }

    /** The import date of a data version is the calendar date in Berlin (US-105). */
    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Europe/Berlin"));
    }

    /** The names are the values of the program argument {@code --source}, see {@link ImportSourceNames} (#51). */
    @Bean
    ImportSourceSelection importSourceSelection(
            @Qualifier("importBerlinHeatSupplyAreas") ImportHeatSupplyAreas berlin,
            @Qualifier("importHamburgHeatSupplyAreas") ImportHeatSupplyAreas hamburg,
            @Qualifier("importBerlinAddresses") ImportAddresses berlinAddresses,
            @Qualifier("importHamburgAddresses") ImportAddresses hamburgAddresses,
            @Qualifier("importBerlinBuildings") ImportBuildingCheck berlinBuildings,
            @Qualifier("importBerlinGeothermalPermission") ImportBuildingCheck berlinGeothermalPermission,
            @Qualifier("importBerlinGroundSourceYield") ImportBuildingCheck berlinGroundSourceYield,
            @Qualifier("importBerlinSolarPotential") ImportBuildingCheck berlinSolarPotential,
            @Qualifier("importHamburgHeatPumpPotential") ImportBuildingCheck hamburgHeatPumpPotential,
            @Qualifier("importHamburgHeatingMix") ImportBuildingCheck hamburgHeatingMix,
            @Qualifier("importHamburgSolarPotential") ImportBuildingCheck hamburgSolarPotential) {
        return new ImportSourceSelection(Map.ofEntries(
                Map.entry(ImportSourceNames.BERLIN, berlin),
                Map.entry(ImportSourceNames.BERLIN_ADDRESSES, berlinAddresses),
                Map.entry(ImportSourceNames.BERLIN_BUILDINGS, berlinBuildings),
                Map.entry(ImportSourceNames.BERLIN_GEOTHERMAL_PERMISSION, berlinGeothermalPermission),
                Map.entry(ImportSourceNames.BERLIN_GROUND_SOURCE_YIELD, berlinGroundSourceYield),
                Map.entry(ImportSourceNames.BERLIN_SOLAR_POTENTIAL, berlinSolarPotential),
                Map.entry(ImportSourceNames.HAMBURG, hamburg),
                Map.entry(ImportSourceNames.HAMBURG_ADDRESSES, hamburgAddresses),
                Map.entry(ImportSourceNames.HAMBURG_HEAT_PUMP_POTENTIAL, hamburgHeatPumpPotential),
                Map.entry(ImportSourceNames.HAMBURG_HEATING_MIX, hamburgHeatingMix),
                Map.entry(ImportSourceNames.HAMBURG_SOLAR_POTENTIAL, hamburgSolarPotential)));
    }
}
