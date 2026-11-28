package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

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
}
