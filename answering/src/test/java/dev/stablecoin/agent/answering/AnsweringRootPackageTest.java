package dev.stablecoin.agent.answering;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;

class AnsweringRootPackageTest {

    @Test
    void shouldKeepEveryClassInRootPackage() throws IOException, URISyntaxException {
        classes().should().resideInAPackage("dev.stablecoin.agent.answering..").check(productionClasses());
    }

    // The deployable's own production classes, which the test classpath holds as a jar or a directory.
    private static JavaClasses productionClasses() throws IOException, URISyntaxException {
        var location = Path.of(AnsweringApplication.class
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
