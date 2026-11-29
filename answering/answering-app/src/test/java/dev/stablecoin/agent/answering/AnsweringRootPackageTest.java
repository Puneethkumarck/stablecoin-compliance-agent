package dev.stablecoin.agent.answering;

import static dev.stablecoin.agent.answering.ArchitectureRules.ROOT;
import static dev.stablecoin.agent.answering.ArchitectureRules.classesInRootPackage;
import static dev.stablecoin.agent.answering.ArchitectureRules.productionClasses;

import org.junit.jupiter.api.Test;

class AnsweringRootPackageTest {

    @Test
    void shouldKeepEveryClassInRootPackage() {
        classesInRootPackage(ROOT).check(productionClasses());
    }
}
