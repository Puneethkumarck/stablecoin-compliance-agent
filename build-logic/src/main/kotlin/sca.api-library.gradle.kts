// The -api contract modules: plain Java libraries with unit tests and shared test fixtures (design D4).
import dev.stablecoin.agent.buildlogic.catalogLibrary

plugins {
    `java-library`
    `java-test-fixtures`
    id("sca.java-conventions")
    id("sca.module-rules")
}

dependencies {
    // Only constrains versions; puts no Spring Boot classes on the classpath, so the module rules allow it.
    testFixturesImplementation(platform(catalogLibrary("spring-boot-dependencies")))
    testFixturesImplementation("org.assertj:assertj-core")
}
