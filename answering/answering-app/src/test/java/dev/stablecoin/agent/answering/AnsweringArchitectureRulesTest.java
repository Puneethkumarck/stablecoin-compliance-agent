package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.stablecoin.agent.answering.archfixture.applicationjdbc.application.ListenerUsingJdbc;
import dev.stablecoin.agent.answering.archfixture.applicationjpa.application.ListenerUsingEntityManager;
import dev.stablecoin.agent.answering.archfixture.applicationtoinfrastructure.application.ApplicationUsingInfrastructure;
import dev.stablecoin.agent.answering.archfixture.domainjpa.domain.DomainEntity;
import dev.stablecoin.agent.answering.archfixture.domainspring.domain.DomainUsingSpringWeb;
import dev.stablecoin.agent.answering.archfixture.domaintoapplication.domain.DomainUsingApplication;
import dev.stablecoin.agent.answering.archfixture.domaintoinfrastructure.domain.DomainUsingInfrastructure;
import dev.stablecoin.agent.answering.archfixture.infrastructuretoapplication.infrastructure.InfrastructureUsingApplication;
import dev.stablecoin.agent.answering.archfixture.inheritedadapter.infrastructure.InheritedPublicAdapter;
import dev.stablecoin.agent.answering.archfixture.outsidelayers.StrayClass;
import dev.stablecoin.agent.answering.archfixture.publicadapter.infrastructure.PublicAdapter;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Negative tests: each architecture rule runs against test-only classes that break it, and must report them
 * (testing-standards §10). A rule that stops matching its fixture fails here.
 */
class AnsweringArchitectureRulesTest {

    private static final String FIXTURES = "dev.stablecoin.agent.answering.archfixture";

    static List<Arguments> violations() {
        return List.of(
                violation(
                        "applicationjdbc",
                        ArchitectureRules::applicationDoesNotUsePersistence,
                        ListenerUsingJdbc.class),
                violation(
                        "applicationjpa",
                        ArchitectureRules::applicationDoesNotUsePersistence,
                        ListenerUsingEntityManager.class),
                violation("outsidelayers", ArchitectureRules::classesSitInLayers, StrayClass.class),
                violation(
                        "domaintoinfrastructure",
                        ArchitectureRules::layersPointToTheDomain,
                        DomainUsingInfrastructure.class),
                violation(
                        "domaintoapplication", ArchitectureRules::layersPointToTheDomain, DomainUsingApplication.class),
                violation(
                        "applicationtoinfrastructure",
                        ArchitectureRules::layersPointToTheDomain,
                        ApplicationUsingInfrastructure.class),
                violation(
                        "infrastructuretoapplication",
                        ArchitectureRules::layersPointToTheDomain,
                        InfrastructureUsingApplication.class),
                violation("domainspring", ArchitectureRules::domainUsesOnlyAllowedSpring, DomainUsingSpringWeb.class),
                violation("domainjpa", ArchitectureRules::domainDoesNotUseJpa, DomainEntity.class),
                violation("publicadapter", ArchitectureRules::adaptersArePackagePrivate, PublicAdapter.class),
                violation(
                        "inheritedadapter",
                        ArchitectureRules::adaptersArePackagePrivate,
                        InheritedPublicAdapter.class));
    }

    @ParameterizedTest(name = "{0} reports {2}")
    @MethodSource("violations")
    void shouldReportViolatingFixtureClass(String fixture, Function<String, ArchRule> rule, Class<?> violator) {
        // given
        var base = FIXTURES + "." + fixture;

        // when
        var details = rule.apply(base)
                .evaluate(fixtureClasses(base))
                .getFailureReport()
                .getDetails();

        // then
        assertThat(details).anyMatch(detail -> detail.contains(violator.getName()));
    }

    static List<Arguments> allowed() {
        return List.of(
                Arguments.of("domainallowedspring", (Function<String, ArchRule>)
                        ArchitectureRules::domainUsesOnlyAllowedSpring),
                Arguments.of("packageprivateadapter", (Function<String, ArchRule>)
                        ArchitectureRules::adaptersArePackagePrivate));
    }

    @ParameterizedTest(name = "{0} passes")
    @MethodSource("allowed")
    void shouldNotReportAllowedFixtureClasses(String fixture, Function<String, ArchRule> rule) {
        // given
        var base = FIXTURES + "." + fixture;

        // when
        var details = rule.apply(base)
                .evaluate(fixtureClasses(base))
                .getFailureReport()
                .getDetails();

        // then
        assertThat(details).isEmpty();
    }

    @Test
    void shouldFailRootPackageRuleOnNoClasses() {
        // given
        var noClasses = fixtureClasses(FIXTURES + ".empty");

        // when / then
        assertThatThrownBy(() -> ArchitectureRules.classesInRootPackage("dev.stablecoin.agent.answering")
                        .check(noClasses))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("failed to check any classes");
    }

    private static Arguments violation(String fixture, Function<String, ArchRule> rule, Class<?> violator) {
        return Arguments.of(fixture, rule, violator);
    }

    private static JavaClasses fixtureClasses(String base) {
        return new ClassFileImporter().importPackages(base);
    }
}
