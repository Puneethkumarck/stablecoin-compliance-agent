package dev.stablecoin.agent.ingester.infrastructure.messaging;

import io.namastack.outbox.OutboxProcessingScheduler;
import io.namastack.outbox.completion.OutboxCompletionBatcher;
import io.namastack.outbox.instance.OutboxInstanceRegistry;
import io.namastack.outbox.partition.PartitionCoordinator;
import java.util.Set;
import org.springframework.boot.sql.init.dependency.AbstractBeansOfTypeDependsOnDatabaseInitializationDetector;

/**
 * Orders namastack's database-touching beans after Flyway (design D9, engineering-decisions Flyway row). Boot orders
 * Flyway only before the beans it knows need the database. In namastack 2.0.0 these beans already do their work in
 * {@code SmartLifecycle.start()}, after every singleton, so this keeps the order explicit if a later release moves
 * that work into a constructor or an init callback. Registered in {@code META-INF/spring.factories}.
 */
class OutboxDatabaseInitializationDetector extends AbstractBeansOfTypeDependsOnDatabaseInitializationDetector {

    @Override
    protected Set<Class<?>> getDependsOnDatabaseInitializationBeanTypes() {
        return Set.of(
                OutboxInstanceRegistry.class,
                PartitionCoordinator.class,
                OutboxProcessingScheduler.class,
                OutboxCompletionBatcher.class);
    }
}
