package dev.stablecoin.agent.buildlogic

import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class TestTiersTest {

    @TempDir lateinit var dir: File

    private fun deployable(plugins: String = """id("sca.spring-boot-deployable")"""): FixtureBuild =
        FixtureBuild(dir)
            .settings("app")
            .write("app/build.gradle.kts", "plugins {\n$plugins\n}")
            .write(
                "app/src/main/java/dev/stablecoin/agent/FixtureApplication.java",
                """
                package dev.stablecoin.agent;

                public class FixtureApplication {
                    public static void main(String[] args) {}
                }
                """,
            )

    private fun FixtureBuild.testIn(sourceSet: String, name: String, body: String = "", tag: String = ""): FixtureBuild =
        write(
            "app/src/$sourceSet/java/dev/stablecoin/agent/$name.java",
            """
            package dev.stablecoin.agent;

            import static org.assertj.core.api.Assertions.assertThat;

            import org.junit.jupiter.api.Tag;
            import org.junit.jupiter.api.Test;

            ${if (tag.isEmpty()) "" else "@Tag(\"$tag\")"}
            class $name {
                @Test
                void shouldRun() {
                    $body
                    assertThat(true).isTrue();
                }
            }
            """,
        )

    private fun FixtureBuild.withAllTiers(): FixtureBuild =
        testIn("test", "UnitTierTest").testIn("integration-test", "IntegrationTierIT").testIn("business-test", "BusinessTierBT")

    @Test
    fun shouldRunEachTierWithItsOwnTask() {
        val build = deployable().withAllTiers()

        val result = build.succeeds(":app:integrationTest", *SKIP_FORMATTING)

        assertThat(result.task(":app:integrationTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(result.task(":app:test")).isNull()
        assertThat(result.task(":app:businessTest")).isNull()
        assertThat(dir.resolve("app/build/test-results/integrationTest/TEST-dev.stablecoin.agent.IntegrationTierIT.xml"))
            .exists()
    }

    @Test
    fun shouldShareTestFixturesWithEveryTier() {
        val build =
            deployable()
                .write(
                    "app/src/testFixtures/java/dev/stablecoin/agent/SampleFixtures.java",
                    """
                    package dev.stablecoin.agent;

                    public final class SampleFixtures {
                        public static final String SOME_VALUE = "value";

                        private SampleFixtures() {}
                    }
                    """,
                )
        val usesFixture = "assertThat(SampleFixtures.SOME_VALUE).isEqualTo(\"value\");"
        build.testIn("test", "UnitTierTest", usesFixture)
            .testIn("integration-test", "IntegrationTierIT", usesFixture)
            .testIn("business-test", "BusinessTierBT", usesFixture)

        val result = build.succeeds(":app:test", ":app:integrationTest", ":app:businessTest", *SKIP_FORMATTING)

        assertThat(result.task(":app:test")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(result.task(":app:integrationTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(result.task(":app:businessTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }

    @Test
    fun shouldRunTestIntegrationAndBusinessTiersInBuild() {
        val build = deployable().withAllTiers()

        val result = build.succeeds("build", *SKIP_FORMATTING)

        val order = result.tasks.map { it.path }
        assertThat(result.task(":app:test")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(result.task(":app:integrationTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(result.task(":app:businessTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(order.indexOf(":app:integrationTest")).isGreaterThan(order.indexOf(":app:test"))
        assertThat(order.indexOf(":app:businessTest")).isGreaterThan(order.indexOf(":app:integrationTest"))
    }

    @Test
    fun shouldNotRunEvaluationTestInBuildOrCheck() {
        val build =
            deployable("""id("sca.spring-boot-deployable")
id("sca.evaluation-test")""")
                .testIn("evaluation-test", "AlwaysFailsEvaluationTest", "assertThat(false).isTrue();", tag = "evaluation")

        val result = build.succeeds("build", "check", *SKIP_FORMATTING)

        assertThat(result.task(":app:evaluationTest")).isNull()
    }

    @Test
    fun shouldRunTaggedEvaluationTestsOnRequest() {
        val build =
            deployable("""id("sca.spring-boot-deployable")
id("sca.evaluation-test")""")
                .withAllTiers()
                .testIn("evaluation-test", "ScoringEvaluationTest", tag = "evaluation")

        val result = build.succeeds("evaluationTest", *SKIP_FORMATTING)

        assertThat(result.task(":app:evaluationTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(result.task(":app:test")).isNull()
        assertThat(result.task(":app:integrationTest")).isNull()
        assertThat(result.task(":app:businessTest")).isNull()
        assertThat(dir.resolve("app/build/test-results/evaluationTest/TEST-dev.stablecoin.agent.ScoringEvaluationTest.xml"))
            .exists()
    }

    @Test
    fun shouldPassEmptyEvaluationTestWithoutApiKey() {
        val build = deployable("""id("sca.spring-boot-deployable")
id("sca.evaluation-test")""")

        val result = build.succeeds("evaluationTest", *SKIP_FORMATTING)

        assertThat(result.task(":app:evaluationTest")?.outcome).isIn(TaskOutcome.SUCCESS, TaskOutcome.NO_SOURCE)
    }

    @Test
    fun shouldPassEvaluationTestWithSourcesButNoTests() {
        val build =
            deployable("""id("sca.spring-boot-deployable")
id("sca.evaluation-test")""")
                .write(
                    "app/src/evaluation-test/java/dev/stablecoin/agent/EvaluationSupport.java",
                    """
                    package dev.stablecoin.agent;

                    final class EvaluationSupport {
                        private EvaluationSupport() {}
                    }
                    """,
                )

        val result = build.succeeds("evaluationTest", *SKIP_FORMATTING)

        assertThat(result.task(":app:evaluationTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }

    @Test
    fun shouldPassBuildWithEmptyTiers() {
        val build = deployable()

        val result = build.succeeds("build", *SKIP_FORMATTING)

        assertThat(result.task(":app:build")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }
}
