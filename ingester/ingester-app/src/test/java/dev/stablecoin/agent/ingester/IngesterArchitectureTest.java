package dev.stablecoin.agent.ingester;

import static dev.stablecoin.agent.ingester.ArchitectureRules.ROOT;
import static dev.stablecoin.agent.ingester.ArchitectureRules.adaptersArePackagePrivate;
import static dev.stablecoin.agent.ingester.ArchitectureRules.applicationDoesNotUsePersistence;
import static dev.stablecoin.agent.ingester.ArchitectureRules.classesSitInLayers;
import static dev.stablecoin.agent.ingester.ArchitectureRules.domainDoesNotUseJpa;
import static dev.stablecoin.agent.ingester.ArchitectureRules.domainUsesOnlyAllowedSpring;
import static dev.stablecoin.agent.ingester.ArchitectureRules.layersPointToTheDomain;
import static dev.stablecoin.agent.ingester.ArchitectureRules.noControllers;
import static dev.stablecoin.agent.ingester.ArchitectureRules.productionClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import org.junit.jupiter.api.Test;

/** Every architecture rule against the deployable's production classes (testing-standards §10). */
class IngesterArchitectureTest {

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

    @Test
    void shouldHaveNoControllers() {
        noControllers(ROOT).check(PRODUCTION);
    }
}
