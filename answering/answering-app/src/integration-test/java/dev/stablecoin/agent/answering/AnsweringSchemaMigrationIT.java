package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class AnsweringSchemaMigrationIT extends FullContextIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldEnableVectorExtensionInFirstMigration() {
        // given
        var expected = new MigratedSchema(
                new AppliedMigration("1", "3 enable vector extension", true),
                new InstalledExtension("vector", "0.8.7"));

        // when
        var actual = new MigratedSchema(firstMigration(), vectorExtension());

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldCreateEventInboxColumns() {
        // given
        var expected = new InboxTable(
                List.of(
                        new TableColumn("event_id", "uuid", false),
                        new TableColumn("topic", "text", false),
                        new TableColumn("record_key", "text", false),
                        new TableColumn("event_type", "text", false),
                        new TableColumn("kafka_partition", "integer", false),
                        new TableColumn("kafka_offset", "bigint", false),
                        new TableColumn("payload", "jsonb", false),
                        new TableColumn("received_at", "timestamp with time zone", false)),
                List.of("event_id"));

        // when
        var actual = new InboxTable(inboxColumns(), inboxPrimaryKey());

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private List<TableColumn> inboxColumns() {
        return jdbcTemplate.query(
                """
                SELECT column_name, data_type, is_nullable FROM information_schema.columns
                WHERE table_schema = current_schema() AND table_name = 'event_inbox'
                ORDER BY ordinal_position
                """,
                (row, rowNumber) -> new TableColumn(
                        row.getString("column_name"),
                        row.getString("data_type"),
                        "YES".equals(row.getString("is_nullable"))));
    }

    private List<String> inboxPrimaryKey() {
        return jdbcTemplate.queryForList("""
                SELECT kcu.column_name FROM information_schema.table_constraints tc
                JOIN information_schema.key_column_usage kcu
                  ON kcu.constraint_name = tc.constraint_name AND kcu.table_schema = tc.table_schema
                WHERE tc.table_schema = current_schema() AND tc.table_name = 'event_inbox'
                  AND tc.constraint_type = 'PRIMARY KEY'
                ORDER BY kcu.ordinal_position
                """, String.class);
    }

    private AppliedMigration firstMigration() {
        return jdbcTemplate.queryForObject(
                "SELECT version, description, success FROM flyway_schema_history WHERE version = '1'",
                (row, rowNumber) -> new AppliedMigration(
                        row.getString("version"), row.getString("description"), row.getBoolean("success")));
    }

    private InstalledExtension vectorExtension() {
        return jdbcTemplate.queryForObject(
                "SELECT extname, extversion FROM pg_extension WHERE extname = 'vector'",
                (row, rowNumber) -> new InstalledExtension(row.getString("extname"), row.getString("extversion")));
    }

    private record MigratedSchema(AppliedMigration firstMigration, InstalledExtension vector) {}

    private record AppliedMigration(String version, String description, boolean success) {}

    private record InstalledExtension(String name, String version) {}

    private record InboxTable(List<TableColumn> columns, List<String> primaryKey) {}

    private record TableColumn(String name, String type, boolean nullable) {}
}
