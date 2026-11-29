package dev.stablecoin.agent.ingester;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static lombok.AccessLevel.PRIVATE;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import lombok.NoArgsConstructor;
import lombok.SneakyThrows;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarFile;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;

/**
 * The ingester's architecture rules, each built from a base package so that the same rule runs against the production
 * classes ({@link IngesterArchitectureTest}) and against test-only fixtures ({@link IngesterArchitectureRulesTest}).
 * Answering has a near copy without {@link #noControllers} (testing-standards §10).
 */
@NoArgsConstructor(access = PRIVATE)
final class ArchitectureRules {

    static final String ROOT = "dev.stablecoin.agent.ingester";

    // Strict: an empty class set fails, so a broken production import is caught.
    static ArchRule classesInRootPackage(String base) {
        return classes().should().resideInAPackage(base + "..");
    }

    // Never empty: the main application class is part of the checked set.
    static ArchRule classesSitInLayers(String base) {
        return classes()
                .should()
                .resideInAnyPackage(base + ".domain..", base + ".application..", base + ".infrastructure..")
                .orShould()
                .beAnnotatedWith(SpringBootApplication.class);
    }

    // Empty layers are allowed through withOptionalLayers, the layered rule's form of allowEmptyShould.
    static ArchRule layersPointToTheDomain(String base) {
        return layeredArchitecture()
                .consideringOnlyDependenciesInLayers()
                .withOptionalLayers(true)
                .layer("APPLICATION")
                .definedBy(base + ".application..")
                .layer("DOMAIN")
                .definedBy(base + ".domain..")
                .layer("INFRASTRUCTURE")
                .definedBy(base + ".infrastructure..")
                .whereLayer("APPLICATION")
                .mayOnlyAccessLayers("DOMAIN")
                .whereLayer("INFRASTRUCTURE")
                .mayOnlyAccessLayers("DOMAIN")
                .whereLayer("DOMAIN")
                .mayNotAccessAnyLayer();
    }

    static ArchRule domainUsesOnlyAllowedSpring(String base) {
        return noClasses()
                .that()
                .resideInAPackage(base + ".domain..")
                .should()
                .dependOnClassesThat(resideInAPackage("org.springframework..")
                        .and(resideOutsideOfPackages(
                                "org.springframework.stereotype..",
                                "org.springframework.transaction..",
                                "org.springframework.data.domain..")))
                .allowEmptyShould(true);
    }

    static ArchRule domainDoesNotUseJpa(String base) {
        return noClasses()
                .that()
                .resideInAPackage(base + ".domain..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("jakarta.persistence..")
                .allowEmptyShould(true);
    }

    // The layered rule considers only our own packages, so it can't see a listener writing to the database itself.
    static ArchRule applicationDoesNotUsePersistence(String base) {
        return noClasses()
                .that()
                .resideInAPackage(base + ".application..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "jakarta.persistence..",
                        "java.sql..",
                        "org.springframework.jdbc..",
                        "org.springframework.data.repository..",
                        "org.springframework.data.jpa..")
                .allowEmptyShould(true);
    }

    // An adapter is an infrastructure class that implements a domain interface, directly or through a superclass.
    static ArchRule adaptersArePackagePrivate(String base) {
        return classes()
                .that()
                .resideInAPackage(base + ".infrastructure..")
                .and()
                .implement(resideInAPackage(base + ".domain.."))
                .should()
                .notBePublic()
                .allowEmptyShould(true);
    }

    // The ingester serves no API (ADR 0019). Meta-annotation catches @Controller, @RestController and both advices.
    static ArchRule noControllers(String base) {
        return noClasses()
                .that()
                .resideInAPackage(base + "..")
                .should()
                .beMetaAnnotatedWith(Controller.class)
                .orShould()
                .beMetaAnnotatedWith(ControllerAdvice.class)
                .allowEmptyShould(true);
    }

    // The deployable's own production classes, which the test classpath holds as a jar or a directory.
    @SneakyThrows
    static JavaClasses productionClasses() {
        var location = Path.of(IngesterApplication.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        if (Files.isDirectory(location)) {
            return new ClassFileImporter().importPath(location);
        }
        try (var jar = new JarFile(location.toFile())) {
            return new ClassFileImporter().importJar(jar);
        }
    }
}
