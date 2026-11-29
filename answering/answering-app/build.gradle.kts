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
    // JPA for the inbox adapter (brings JDBC); Spring Kafka for the inbox listener (design D1).
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // Shared Testcontainers setup for the integration and business tiers (design D12, D13).
    testFixturesApi("org.springframework.boot:spring-boot-starter-test")
    testFixturesApi("org.testcontainers:testcontainers-postgresql")
    testFixturesApi("org.testcontainers:testcontainers-kafka")
    // OutagePostgres cuts the database off through a Toxiproxy (#8 design D7).
    testFixturesApi("org.testcontainers:testcontainers-toxiproxy")
    // RestControllerAbstractTest: MockMvc, and ApiError to read error bodies (implementation does not reach testFixtures).
    testFixturesApi("org.springframework.boot:spring-boot-starter-webmvc-test")
    testFixturesImplementation(project(":answering:answering-api"))
    // The contract's fixed events and wire-format fixture, and Kafka's clients for the raw producer and topic setup.
    testFixturesApi(testFixtures(project(":ingester:ingester-api")))
    testFixturesApi("org.apache.kafka:kafka-clients")

    testImplementation(libs.archunit)
    // Negative-test fixtures only: a JPA entity and a Pageable in the domain. Production has neither.
    testImplementation("jakarta.persistence:jakarta.persistence-api")
    testImplementation("org.springframework.data:spring-data-commons")
    // Negative-test fixture for the application-persistence rule: a listener holding a JdbcTemplate.
    testImplementation("org.springframework:spring-jdbc")
    // Schema tests read the migrated database with JdbcTemplate; health tests call actuator with RestClient.
    "integrationTestImplementation"("org.springframework:spring-jdbc")
    "integrationTestImplementation"("org.springframework:spring-web")
    // The error-format probe controller's constraints; the validation starter reaches this suite only at runtime.
    "integrationTestImplementation"("jakarta.validation:jakarta.validation-api")
    // Inbox tests read payloads back with JsonMapper and commit adapter writes with TransactionTemplate.
    "integrationTestImplementation"("tools.jackson.core:jackson-databind")
    "integrationTestImplementation"("org.springframework:spring-tx")
    // Dead-letter tests look up the context's KafkaTemplate and read the consumer counters from its MeterRegistry.
    "integrationTestImplementation"("org.springframework.kafka:spring-kafka")
    "integrationTestImplementation"("io.micrometer:micrometer-core")
}

// ComposeImagesTest compares the root compose.yaml with TestContainerSupport's images (design D13).
// As a declared input, a change to compose.yaml alone re-runs the test instead of leaving it UP-TO-DATE.
tasks.test {
    val composeFile = rootProject.layout.projectDirectory.file("compose.yaml")
    inputs.file(composeFile).withPathSensitivity(PathSensitivity.NONE).withPropertyName("composeFile")
    systemProperty("sca.compose-file", composeFile.asFile.absolutePath)
}
