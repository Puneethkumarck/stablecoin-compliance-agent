package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import io.namastack.outbox.OutboxProcessingScheduler;
import io.namastack.outbox.completion.OutboxCompletionBatcher;
import io.namastack.outbox.instance.OutboxInstanceRegistry;
import io.namastack.outbox.partition.PartitionCoordinator;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitializationDetector;
import org.springframework.core.io.support.SpringFactoriesLoader;

class OutboxDatabaseInitializationDetectorTest {

    @Test
    void shouldReportOutboxBeansThatTouchTheDatabase() {
        // given
        var expected = Set.of(
                OutboxInstanceRegistry.class,
                PartitionCoordinator.class,
                OutboxProcessingScheduler.class,
                OutboxCompletionBatcher.class);

        // when
        var actual = new OutboxDatabaseInitializationDetector().getDependsOnDatabaseInitializationBeanTypes();

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldBeRegisteredForSpringBoot() {
        // when
        var detectors = SpringFactoriesLoader.forDefaultResourceLocation(
                        getClass().getClassLoader())
                .load(DependsOnDatabaseInitializationDetector.class);

        // then
        assertThat(detectors).hasAtLeastOneElementOfType(OutboxDatabaseInitializationDetector.class);
    }
}
