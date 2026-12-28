package de.myheatplan.app.api.schema;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;

/** Read-only queries on the PostgreSQL catalog that the schema tests share. */
final class SchemaInspector {

    /** Liquibase creates its tracking table in lower case on PostgreSQL. */
    static final String CHANGELOG_TABLE = "databasechangelog";

    static final List<String> HEAT_SUPPLY_TABLES = List.of("data_version", "heat_supply_area", "supply_statement");

    /** A text literal in a constraint definition as PostgreSQL prints it. */
    private static final Pattern TEXT_LITERAL = Pattern.compile("'([^']*)'");

    private final JdbcTemplate jdbc;

    SchemaInspector(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    boolean tableExists(String tableName) {
        Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = current_schema() AND table_name = ?
                """, Integer.class, tableName);
        return count != null && count > 0;
    }

    int appliedChangeSetCount() {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + CHANGELOG_TABLE, Integer.class);
        return count == null ? 0 : count;
    }

    /** One line per applied changeset with everything that changes when a changeset is re-applied. */
    List<String> appliedChangeSets() {
        return jdbc.queryForList(
                "SELECT concat_ws('|', id, author, filename, dateexecuted, exectype, md5sum) FROM " + CHANGELOG_TABLE
                        + " ORDER BY orderexecuted",
                String.class);
    }

    List<Column> columns(String tableName) {
        return jdbc.query(
                """
                SELECT column_name, data_type, is_nullable FROM information_schema.columns
                WHERE table_schema = current_schema() AND table_name = ?
                """,
                (row, rowNumber) -> new Column(
                        row.getString("column_name"),
                        row.getString("data_type"),
                        "YES".equals(row.getString("is_nullable"))),
                tableName);
    }

    List<String> indexDefinitions(String tableName) {
        return jdbc.queryForList(
                "SELECT indexdef FROM pg_indexes WHERE schemaname = current_schema() AND tablename = ?",
                String.class,
                tableName);
    }

    /** The text literals of the single check constraint on the column. */
    List<String> allowedValues(String tableName, String columnName) {
        String definition = jdbc.queryForObject("""
                SELECT pg_get_constraintdef(c.oid)
                FROM pg_constraint c JOIN pg_attribute a ON a.attrelid = c.conrelid AND c.conkey = ARRAY[a.attnum]
                WHERE c.contype = 'c' AND c.conrelid = to_regclass(?) AND a.attname = ?
                """, String.class, tableName, columnName);
        return TEXT_LITERAL
                .matcher(definition)
                .results()
                .map(literal -> literal.group(1))
                .toList();
    }

    /** A table column as reported by {@code information_schema.columns}. */
    record Column(String name, String dataType, boolean nullable) {

        static Column required(String name, String dataType) {
            return new Column(name, dataType, false);
        }

        static Column optional(String name, String dataType) {
            return new Column(name, dataType, true);
        }
    }
}
