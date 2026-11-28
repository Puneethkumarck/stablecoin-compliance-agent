// Applied to every Java module: one Java version, enforced formatting and coverage (design D5 to D7).
import dev.stablecoin.agent.buildlogic.catalogLibrary
import dev.stablecoin.agent.buildlogic.catalogVersion

plugins {
    java
    jacoco
    id("com.diffplug.spotless")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

// Every class is referenced through an import: fully qualified type names are replaced by imports,
// and unused imports are removed. palantir-java-format then formats the file, and importOrder runs last,
// because palantir sorts imports alphabetically. The order is coding-standards.md §6.6: static imports,
// a blank line, then one block of internal, com, other third-party, java, jakarta and org imports.
spotless {
    java {
        target("src/*/java/**/*.java")
        shortenFullyQualifiedTypes()
        removeUnusedImports()
        palantirJavaFormat(catalogVersion("palantir-java-format"))
        importOrder("\\#", "dev.stablecoin.agent|com||java|jakarta|org")
        formatAnnotations()
    }
}

// Lombok in every source set (main, test fixtures and each test tier), at the version the Spring Boot BOM manages.
sourceSets.configureEach {
    listOf(compileOnlyConfigurationName, annotationProcessorConfigurationName).forEach { configuration ->
        dependencies.add(configuration, dependencies.platform(catalogLibrary("spring-boot-dependencies")))
        dependencies.add(configuration, "org.projectlombok:lombok")
    }
}

// Every module tests with JUnit Jupiter, at the version the Spring Boot BOM manages.
dependencies {
    testImplementation(platform(catalogLibrary("spring-boot-dependencies")))
    testImplementation("org.assertj:assertj-core")
}

testing {
    suites {
        named<JvmTestSuite>("test") {
            useJUnitJupiter()
        }
    }
}

// Coverage counts every test task except the evaluation suite, and leaves out code that needs no test.
val coverageExcludes = listOf("**/*Application.class", "**/*MapperImpl.class")
val coveredTestTasks = tasks.withType<Test>().matching { it.name != "evaluationTest" }
// Each test task writes build/jacoco/<task>.exec; the evaluation suite's file is left out.
val coverageData =
    layout.buildDirectory.dir("jacoco").map { dir ->
        dir.asFileTree.matching {
            include("*.exec")
            exclude("evaluationTest.exec")
        }
    }

jacoco {
    toolVersion = catalogVersion("jacoco")
}

tasks.jacocoTestReport {
    executionData.setFrom(coverageData)
    mustRunAfter(coveredTestTasks)
    classDirectories.setFrom(sourceSets.main.map { it.output.classesDirs.asFileTree.matching { exclude(coverageExcludes) } })
    reports {
        xml.required = true
        html.required = true
    }
}

tasks.jacocoTestCoverageVerification {
    executionData.setFrom(coverageData)
    mustRunAfter(coveredTestTasks)
    classDirectories.setFrom(sourceSets.main.map { it.output.classesDirs.asFileTree.matching { exclude(coverageExcludes) } })
    // JaCoCo skips verification when no test wrote execution data, which would let untested code pass.
    // Verify whenever there are classes to measure, so untested code counts as 0% covered.
    val measuredClasses = classDirectories
    setOnlyIf("There are classes to measure") { !measuredClasses.asFileTree.isEmpty }
    violationRules {
        rule {
            element = "BUNDLE"
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.80".toBigDecimal()
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "0.70".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification, tasks.jacocoTestReport)
}
