package dev.stablecoin.agent.ingester;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FreshDatabaseContextIT {

    @Test
    void shouldDropItsDatabaseOnClose() {
        // given
        var expected = new Lifetime(true, false);

        // when
        boolean existedWhileOpen;
        String databaseName;
        try (var fresh = FreshDatabaseContext.start()) {
            databaseName = fresh.databaseName();
            existedWhileOpen = FreshDatabaseContext.exists(databaseName);
        }
        var actual = new Lifetime(existedWhileOpen, FreshDatabaseContext.exists(databaseName));

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private record Lifetime(boolean existedWhileOpen, boolean existsAfterClose) {}
}
