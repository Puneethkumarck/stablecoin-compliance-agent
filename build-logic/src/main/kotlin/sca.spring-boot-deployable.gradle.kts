// The ingester and Answering: Spring Boot applications with unit, integration and business test tiers (design D3 to D5).
plugins {
    id("org.springframework.boot")
    id("io.spring.dependency-management")
    `java-test-fixtures`
    id("sca.java-conventions")
    id("sca.module-rules")
}

dependencies {
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testFixturesImplementation("org.assertj:assertj-core")
    testFixturesImplementation("org.mockito:mockito-core")
}

// Tier directories are kebab-case (src/integration-test), task names camelCase (integrationTest).
testing {
    suites {
        val integrationTest by registering(JvmTestSuite::class) {
            sources {
                java.setSrcDirs(listOf("src/integration-test/java"))
                resources.setSrcDirs(listOf("src/integration-test/resources"))
            }
        }
        val businessTest by registering(JvmTestSuite::class) {
            sources {
                java.setSrcDirs(listOf("src/business-test/java"))
                resources.setSrcDirs(listOf("src/business-test/resources"))
            }
        }
        withType<JvmTestSuite>().configureEach {
            useJUnitJupiter()
            if (name != "test") {
                dependencies {
                    implementation(project())
                    implementation(testFixtures(project()))
                    implementation("org.springframework.boot:spring-boot-starter-test")
                }
            }
        }
    }
}

tasks.named("integrationTest") { shouldRunAfter(tasks.test) }
tasks.named("businessTest") { shouldRunAfter(tasks.named("integrationTest")) }

tasks.check {
    dependsOn(testing.suites.named("integrationTest"), testing.suites.named("businessTest"))
}
