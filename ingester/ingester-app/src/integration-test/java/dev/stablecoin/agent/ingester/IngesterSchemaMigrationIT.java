package dev.stablecoin.agent.ingester;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class IngesterSchemaMigrationIT extends FullContextIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldApplyBaselineAndOutboxMigrations() {
        // given
        var expected = List.of(
                new AppliedMigration("1", "3 baseline", true),
                new AppliedMigration("2", "5 create outbox tables", true));

        // when
        var actual = jdbcTemplate.query(
                "SELECT version, description, success FROM flyway_schema_history WHERE version IS NOT NULL"
                        + " ORDER BY installed_rank",
                (row, rowNumber) -> new AppliedMigration(
                        row.getString("version"), row.getString("description"), row.getBoolean("success")));

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private record AppliedMigration(String version, String description, boolean success) {}
}
