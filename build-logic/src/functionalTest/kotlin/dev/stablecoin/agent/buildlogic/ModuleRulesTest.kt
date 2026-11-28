package dev.stablecoin.agent.buildlogic

import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ModuleRulesTest {

    @TempDir lateinit var dir: File

    /** The real four-module graph: answering uses both -api modules, the ingester only its own. */
    private fun fourModules(
        ingester: String = "",
        ingesterApi: String = "",
        answeringApi: String = "",
    ): FixtureBuild =
        FixtureBuild(dir)
            .write(
                "settings.gradle.kts",
                """
                dependencyResolutionManagement {
                    repositories {
                        mavenCentral()
                        maven { url = uri("local-repo") }
                    }
                }
                rootProject.name = "fixture"
                include("ingester", "ingester-api", "answering", "answering-api")
                """,
            )
            .write(
                "ingester/build.gradle.kts",
                """
                plugins { id("sca.spring-boot-deployable") }
                dependencies {
                    implementation(project(":ingester-api"))
                    $ingester
                }
                """,
            )
            .write(
                "answering/build.gradle.kts",
                """
                plugins { id("sca.spring-boot-deployable") }
                dependencies {
                    implementation(project(":ingester-api"))
                    implementation(project(":answering-api"))
                }
                """,
            )
            .write("ingester-api/build.gradle.kts", "plugins { id(\"sca.api-library\") }\ndependencies {\n$ingesterApi\n}")
            .write("answering-api/build.gradle.kts", "plugins { id(\"sca.api-library\") }\ndependencies {\n$answeringApi\n}")

    private fun FixtureBuild.verify() = fails("verifyModuleRules", "--continue", *SKIP_FORMATTING)

    @Test
    fun shouldFailWhenIngesterDependsOnAnsweringApi() {
        val result = fourModules(ingester = """implementation(project(":answering-api"))""").verify()

        assertThat(result.task(":ingester:verifyModuleRules")?.outcome).isEqualTo(TaskOutcome.FAILED)
        assertThat(result.output)
            .contains(":ingester → :answering-api (implementation): the ingester never depends on Answering (ADR 0019)")
    }

    @Test
    fun shouldFailWhenIngesterDependsOnAnswering() {
        val result = fourModules(ingester = """implementation(project(":answering"))""").verify()

        assertThat(result.output)
            .contains(":ingester → :answering (implementation): the ingester never depends on Answering (ADR 0019)")
    }

    @Test
    fun shouldFailWhenIngesterTestConfigurationDependsOnAnsweringApi() {
        val result = fourModules(ingester = """integrationTestImplementation(testFixtures(project(":answering-api")))""").verify()

        assertThat(result.output)
            .contains(":ingester → :answering-api (integrationTestImplementation): the ingester never depends on Answering")
    }

    @Test
    fun shouldFailWhenIngesterApiDependsOnAnsweringApi() {
        val result = fourModules(ingesterApi = """api(project(":answering-api"))""").verify()

        assertThat(result.output).contains(":ingester-api → :answering-api (api): the -api modules do not depend on each other")
    }

    @Test
    fun shouldFailWhenAnsweringApiDependsOnIngesterApi() {
        val result = fourModules(answeringApi = """implementation(project(":ingester-api"))""").verify()

        assertThat(result.output)
            .contains(":answering-api → :ingester-api (implementation): the -api modules do not depend on each other")
    }

    @Test
    fun shouldFailWhenApiModuleDependsOnSpringBootDirectly() {
        val result =
            fourModules(
                    answeringApi =
                        """
                        implementation(platform(libs.spring.boot.dependencies))
                        implementation("org.springframework.boot:spring-boot")
                        """,
                )
                .verify()

        assertThat(result.output)
            .contains(
                ":answering-api → org.springframework.boot:spring-boot (compileClasspath): the -api modules stay free of Spring Boot",
            )
    }

    @Test
    fun shouldFailWhenApiModuleGetsSpringBootTransitively() {
        val build =
            fourModules(
                    ingesterApi =
                        """
                        implementation(platform(libs.spring.boot.dependencies))
                        implementation("dev.example:boot-user:1.0")
                        """,
                )
                .write(
                    "local-repo/dev/example/boot-user/1.0/boot-user-1.0.pom",
                    """
                    <project xmlns="http://maven.apache.org/POM/4.0.0">
                      <modelVersion>4.0.0</modelVersion>
                      <groupId>dev.example</groupId>
                      <artifactId>boot-user</artifactId>
                      <version>1.0</version>
                      <packaging>pom</packaging>
                      <dependencies>
                        <dependency>
                          <groupId>org.springframework.boot</groupId>
                          <artifactId>spring-boot-autoconfigure</artifactId>
                          <version>4.2.0</version>
                        </dependency>
                      </dependencies>
                    </project>
                    """,
                )

        val result = build.verify()

        assertThat(result.output)
            .contains(
                ":ingester-api → org.springframework.boot:spring-boot-autoconfigure (compileClasspath): the -api modules stay free of Spring Boot",
            )
    }

    @Test
    fun shouldAllowSpringBootBomInApiModule() {
        val build = fourModules(answeringApi = "implementation(platform(libs.spring.boot.dependencies))")

        val result = build.succeeds("verifyModuleRules", *SKIP_FORMATTING)

        assertThat(result.task(":answering-api:verifyModuleRules")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }

    @Test
    fun shouldPassForPermittedModuleGraph() {
        val result = fourModules().succeeds("check", *SKIP_FORMATTING)

        listOf(":ingester", ":ingester-api", ":answering", ":answering-api").forEach {
            assertThat(result.task("$it:verifyModuleRules")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        }
    }

    @Test
    fun shouldStayConfigurationCacheCompatible() {
        val build = fourModules()

        build.succeeds("check", "--configuration-cache", *SKIP_FORMATTING)
        val second = build.succeeds("check", "--configuration-cache", *SKIP_FORMATTING)

        assertThat(second.output).contains("Reusing configuration cache.")
    }
}
