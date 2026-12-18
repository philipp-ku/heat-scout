package de.heatscout.adapters.importing.postgis;

import de.heatscout.domain.shared.heatsupply.ExpectedPeriod;
import de.heatscout.domain.shared.heatsupply.SupplyStatement;
import de.heatscout.usecases.importing.DataVersionMetadata;
import de.heatscout.usecases.importing.HeatSupplyAreaStore;
import de.heatscout.usecases.importing.ImportedArea;
import de.heatscout.usecases.importing.License;
import de.heatscout.usecases.importing.SourceDescription;
import java.sql.Types;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stores imported heat supply areas in PostGIS through JDBC; geometries are transformed to EPSG:4326
 * with {@code ST_Transform} (ADR-0005), versions are switched after success (ADR-0008).
 */
public final class JdbcHeatSupplyAreaStore implements HeatSupplyAreaStore {

    private static final String ID_COLUMN = "id";

    private static final String INSERT_VERSION = """
            INSERT INTO data_version (source_id, status, license_id, license_name, license_url,
                                      attribution_text, data_date, data_date_kind)
            VALUES (?, 'IMPORTING', ?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_AREA = """
            INSERT INTO heat_supply_area (data_version_id, city, area_key, geom)
            VALUES (?, ?, ?, ST_Multi(ST_Transform(ST_GeomFromWKB(?, ?), 4326)))
            """;

    private static final String INSERT_STATEMENT = """
            INSERT INTO supply_statement (area_id, kind, reference_year, category, qualifier,
                                          expected_from, expected_until, network_kind)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String SUPERSEDE_ACTIVE_VERSION = """
            UPDATE data_version SET status = 'SUPERSEDED'
            WHERE status = 'ACTIVE' AND source_id = (SELECT source_id FROM data_version WHERE id = ?)
            """;

    private static final String ACTIVATE_VERSION = """
            UPDATE data_version SET status = 'ACTIVE', activated_at = now()
            WHERE id = ? AND status = 'IMPORTING'
            """;

    private static final String MARK_VERSION_FAILED = "UPDATE data_version SET status = 'FAILED' WHERE id = ?";

    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;

    public JdbcHeatSupplyAreaStore(JdbcClient jdbcClient, TransactionTemplate transactionTemplate) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient, "jdbcClient must not be null");
        this.transactionTemplate = Objects.requireNonNull(transactionTemplate, "transactionTemplate must not be null");
    }

    @Override
    public long beginVersion(DataVersionMetadata metadata) {
        SourceDescription source = metadata.source();
        License license = source.license();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient
                .sql(INSERT_VERSION)
                .param(1, source.sourceId(), Types.VARCHAR)
                .param(2, license.id(), Types.VARCHAR)
                .param(3, license.name(), Types.VARCHAR)
                .param(4, license.url().toString(), Types.VARCHAR)
                .param(5, source.attributionText().orElse(null), Types.VARCHAR)
                .param(6, metadata.dataDate().date(), Types.DATE)
                .param(7, metadata.dataDate().kind().name(), Types.VARCHAR)
                .update(keyHolder, ID_COLUMN);
        return Objects.requireNonNull(keyHolder.getKeyAs(Long.class), "no id generated for data version");
    }

    @Override
    public void storeAreas(long versionId, List<ImportedArea> areas) {
        if (areas.isEmpty()) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> {
            List<Long> areaIds = insertAreas(versionId, areas);
            insertStatements(areas, areaIds);
        });
    }

    @Override
    public void activate(long versionId) {
        transactionTemplate.executeWithoutResult(status -> {
            jdbcClient.sql(SUPERSEDE_ACTIVE_VERSION).param(versionId).update();
            int activated = jdbcClient.sql(ACTIVATE_VERSION).param(versionId).update();
            if (activated == 0) {
                throw new IllegalStateException("data version " + versionId + " is not in status IMPORTING");
            }
        });
    }

    @Override
    public void markFailed(long versionId) {
        jdbcClient.sql(MARK_VERSION_FAILED).param(versionId).update();
    }

    private List<Long> insertAreas(long versionId, List<ImportedArea> areas) {
        JdbcClient.BatchSpec batch = jdbcClient.sql(INSERT_AREA).batch();
        for (ImportedArea imported : areas) {
            batch.entry(entry -> entry.param(versionId)
                    .param(imported.area().city().name())
                    .param(imported.area().sourceRef().areaKey())
                    .param(imported.geometry().wkb())
                    .param(imported.geometry().srid()));
        }
        KeyHolder keyHolder = new GeneratedKeyHolder();
        batch.update(keyHolder, ID_COLUMN);
        // The PostgreSQL driver returns the generated keys in batch order; insertStatements relies on it.
        return keyHolder.getKeyList().stream()
                .map(JdbcHeatSupplyAreaStore::idOf)
                .toList();
    }

    private void insertStatements(List<ImportedArea> areas, List<Long> areaIds) {
        JdbcClient.BatchSpec batch = jdbcClient.sql(INSERT_STATEMENT).batch();
        for (int i = 0; i < areas.size(); i++) {
            long areaId = areaIds.get(i);
            for (SupplyStatement statement : areas.get(i).area().outlook()) {
                batch.entry(entry -> entry.param(1, areaId, Types.BIGINT)
                        .param(2, statement.kind().name(), Types.VARCHAR)
                        .param(3, statement.referenceYear().getValue(), Types.SMALLINT)
                        .param(4, statement.category().name(), Types.VARCHAR)
                        .param(5, nameOrNull(statement.qualifier()), Types.VARCHAR)
                        .param(6, yearOrNull(statement.expectedPeriod().flatMap(ExpectedPeriod::from)), Types.SMALLINT)
                        .param(7, yearOrNull(statement.expectedPeriod().flatMap(ExpectedPeriod::until)), Types.SMALLINT)
                        .param(8, nameOrNull(statement.networkKind()), Types.VARCHAR));
            }
        }
        batch.update();
    }

    private static long idOf(Map<String, Object> keys) {
        return ((Number) keys.get(ID_COLUMN)).longValue();
    }

    private static String nameOrNull(Optional<? extends Enum<?>> value) {
        return value.map(Enum::name).orElse(null);
    }

    private static Integer yearOrNull(Optional<Year> year) {
        return year.map(Year::getValue).orElse(null);
    }
}
