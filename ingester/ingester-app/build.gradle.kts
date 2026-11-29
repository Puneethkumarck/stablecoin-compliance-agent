// The ingester deployable: fetches, archives and parses official texts and publishes events. It serves no API (ADR 0019):
// Spring MVC is here only to serve actuator on the management port (design D9).
plugins {
    id("sca.spring-boot-deployable")
}

dependencies {
    implementation(project(":ingester:ingester-api"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // Shared Testcontainers setup for the integration and business tiers (design D12, D13).
    testFixturesApi("org.springframework.boot:spring-boot-starter-test")
    testFixturesApi("org.testcontainers:testcontainers-postgresql")
    testFixturesApi("org.testcontainers:testcontainers-kafka")

    testImplementation(libs.archunit)
    // Negative-test fixtures only: a JPA entity and a Pageable in the domain. Production has neither.
    testImplementation("jakarta.persistence:jakarta.persistence-api")
    testImplementation("org.springframework.data:spring-data-commons")
    // Schema tests read the migrated database with JdbcTemplate; health tests call actuator with RestClient.
    "integrationTestImplementation"("org.springframework:spring-jdbc")
    "integrationTestImplementation"("org.springframework:spring-web")
}

// ComposeImagesTest compares the root compose.yaml with TestContainerSupport's images (design D13).
// As a declared input, a change to compose.yaml alone re-runs the test instead of leaving it UP-TO-DATE.
tasks.test {
    val composeFile = rootProject.layout.projectDirectory.file("compose.yaml")
    inputs.file(composeFile).withPathSensitivity(PathSensitivity.NONE).withPropertyName("composeFile")
    systemProperty("sca.compose-file", composeFile.asFile.absolutePath)
}
