// The Answering deployable: holds and serves the Library, and is the only service with an API (ADR 0019).
plugins {
    id("sca.spring-boot-deployable")
    id("sca.evaluation-test")
}

dependencies {
    implementation(project(":answering:answering-api"))
    implementation(project(":ingester:ingester-api"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // Shared Testcontainers setup for the integration and business tiers (design D12, D13).
    testFixturesApi("org.springframework.boot:spring-boot-starter-test")
    testFixturesApi("org.testcontainers:testcontainers-postgresql")
    testFixturesApi("org.testcontainers:testcontainers-kafka")
    // RestControllerAbstractTest: MockMvc, and ApiError to read error bodies (implementation does not reach testFixtures).
    testFixturesApi("org.springframework.boot:spring-boot-starter-webmvc-test")
    testFixturesImplementation(project(":answering:answering-api"))

    testImplementation(libs.archunit)
    // Negative-test fixtures only: a JPA entity and a Pageable in the domain. Production has neither.
    testImplementation("jakarta.persistence:jakarta.persistence-api")
    testImplementation("org.springframework.data:spring-data-commons")
    // Schema tests read the migrated database with JdbcTemplate; health tests call actuator with RestClient.
    "integrationTestImplementation"("org.springframework:spring-jdbc")
    "integrationTestImplementation"("org.springframework:spring-web")
    // The error-format probe controller's constraints; the validation starter reaches this suite only at runtime.
    "integrationTestImplementation"("jakarta.validation:jakarta.validation-api")
}

// ComposeImagesTest compares the root compose.yaml with TestContainerSupport's images (design D13).
// As a declared input, a change to compose.yaml alone re-runs the test instead of leaving it UP-TO-DATE.
tasks.test {
    val composeFile = rootProject.layout.projectDirectory.file("compose.yaml")
    inputs.file(composeFile).withPathSensitivity(PathSensitivity.NONE).withPropertyName("composeFile")
    systemProperty("sca.compose-file", composeFile.asFile.absolutePath)
}
