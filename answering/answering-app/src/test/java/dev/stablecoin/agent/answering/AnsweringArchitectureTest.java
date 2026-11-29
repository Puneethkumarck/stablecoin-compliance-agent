package dev.stablecoin.agent.answering;

import static dev.stablecoin.agent.answering.ArchitectureRules.ROOT;
import static dev.stablecoin.agent.answering.ArchitectureRules.adaptersArePackagePrivate;
import static dev.stablecoin.agent.answering.ArchitectureRules.applicationDoesNotUsePersistence;
import static dev.stablecoin.agent.answering.ArchitectureRules.classesSitInLayers;
import static dev.stablecoin.agent.answering.ArchitectureRules.domainDoesNotUseJpa;
import static dev.stablecoin.agent.answering.ArchitectureRules.domainUsesOnlyAllowedSpring;
import static dev.stablecoin.agent.answering.ArchitectureRules.layersPointToTheDomain;
import static dev.stablecoin.agent.answering.ArchitectureRules.productionClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import org.junit.jupiter.api.Test;

/** Every architecture rule against the deployable's production classes (testing-standards §10). */
class AnsweringArchitectureTest {

    private static final JavaClasses PRODUCTION = productionClasses();

    @Test
    void shouldKeepEveryClassInALayer() {
        classesSitInLayers(ROOT).check(PRODUCTION);
    }

    @Test
    void shouldPointLayerDependenciesToTheDomain() {
        layersPointToTheDomain(ROOT).check(PRODUCTION);
    }

    @Test
    void shouldUseOnlyAllowedSpringInTheDomain() {
        domainUsesOnlyAllowedSpring(ROOT).check(PRODUCTION);
    }

    @Test
    void shouldKeepJpaOutOfTheDomain() {
        domainDoesNotUseJpa(ROOT).check(PRODUCTION);
    }

    @Test
    void shouldKeepPersistenceOutOfTheApplicationLayer() {
        applicationDoesNotUsePersistence(ROOT).check(PRODUCTION);
    }

    @Test
    void shouldKeepAdaptersPackagePrivate() {
        adaptersArePackagePrivate(ROOT).check(PRODUCTION);
    }
}
