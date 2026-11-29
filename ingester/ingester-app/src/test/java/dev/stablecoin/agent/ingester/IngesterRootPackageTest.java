package dev.stablecoin.agent.ingester;

import static dev.stablecoin.agent.ingester.ArchitectureRules.ROOT;
import static dev.stablecoin.agent.ingester.ArchitectureRules.classesInRootPackage;
import static dev.stablecoin.agent.ingester.ArchitectureRules.productionClasses;

import org.junit.jupiter.api.Test;

class IngesterRootPackageTest {

    @Test
    void shouldKeepEveryClassInRootPackage() {
        classesInRootPackage(ROOT).check(productionClasses());
    }
}
