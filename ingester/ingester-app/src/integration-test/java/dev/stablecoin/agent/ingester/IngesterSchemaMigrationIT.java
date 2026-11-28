package dev.stablecoin.agent.ingester;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class IngesterSchemaMigrationIT extends FullContextIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldApplyBaselineMigration() {
        // given
        var expected = new AppliedMigration("1", "3 baseline", true);

        // when
        var actual = jdbcTemplate.queryForObject(
                "SELECT version, description, success FROM flyway_schema_history WHERE version = '1'",
                (row, rowNumber) -> new AppliedMigration(
                        row.getString("version"), row.getString("description"), row.getBoolean("success")));

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private record AppliedMigration(String version, String description, boolean success) {}
}
