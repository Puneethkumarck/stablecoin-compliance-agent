package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

import lombok.SneakyThrows;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/** Every migration traces to the ticket that adds it: V{N}__{TICKET}_{description}.sql (project-structure.md §2). */
class MigrationNamingTest {

    private static final Pattern MIGRATION_NAME = Pattern.compile("V\\d+__\\d+_[a-z0-9_]+\\.sql");

    @Test
    void shouldNameEveryMigrationAfterItsTicket() {
        assertThat(migrationFileNames())
                .as("migrations under db/migration")
                .isNotEmpty()
                .allSatisfy(name -> assertThat(name)
                        .as("migration %s must be named V{N}__{TICKET}_{description}.sql", name)
                        .matches(MIGRATION_NAME));
    }

    // Main resources reach the test classpath as a jar or a directory, so read them as classpath resources.
    @SneakyThrows
    private static List<String> migrationFileNames() {
        var resources = new PathMatchingResourcePatternResolver().getResources("classpath*:db/migration/**/*");
        return Arrays.stream(resources)
                .filter(Resource::isReadable)
                .map(Resource::getFilename)
                .filter(Objects::nonNull)
                .filter(name -> !name.isEmpty())
                .toList();
    }
}
