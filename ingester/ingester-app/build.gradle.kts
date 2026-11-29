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
    // The transactional outbox and our own Kafka handler; namastack-outbox-kafka is deliberately not used (design D1).
    implementation(libs.namastack.outbox.starter.jdbc)
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    runtimeOnly("org.postgresql:postgresql")

    // Shared Testcontainers setup for the integration and business tiers (design D12, D13).
    testFixturesApi("org.springframework.boot:spring-boot-starter-test")
    testFixturesApi("org.testcontainers:testcontainers-postgresql")
    testFixturesApi("org.testcontainers:testcontainers-kafka")
    // A proxy in front of a dedicated broker, so outage tests can cut Kafka off without changing its address (#6 D5).
    testFixturesApi("org.testcontainers:testcontainers-toxiproxy")
    // The contract's fixed events and wire-format fixture, for every test tier (project-structure §2).
    testFixturesApi(testFixtures(project(":ingester:ingester-api")))
    // KafkaTopicReader reads the records the publishing tests send.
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
    // Publishing tests use the outbox API, Kafka's consumer and admin clients, TransactionTemplate and JsonMapper.
    "integrationTestImplementation"(libs.namastack.outbox.starter.jdbc)
    "integrationTestImplementation"("org.springframework.kafka:spring-kafka")
    "integrationTestImplementation"("org.springframework:spring-tx")
    "integrationTestImplementation"("tools.jackson.core:jackson-databind")
    // Outage tests read the stuck-record counter from the context's MeterRegistry (#6 design D7).
    "integrationTestImplementation"("io.micrometer:micrometer-core")
}

// ComposeImagesTest compares the root compose.yaml with TestContainerSupport's images (design D13).
// As a declared input, a change to compose.yaml alone re-runs the test instead of leaving it UP-TO-DATE.
tasks.test {
    val composeFile = rootProject.layout.projectDirectory.file("compose.yaml")
    inputs.file(composeFile).withPathSensitivity(PathSensitivity.NONE).withPropertyName("composeFile")
    systemProperty("sca.compose-file", composeFile.asFile.absolutePath)
}
