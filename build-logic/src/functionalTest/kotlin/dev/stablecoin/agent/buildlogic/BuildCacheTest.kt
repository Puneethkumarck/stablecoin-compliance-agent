package dev.stablecoin.agent.buildlogic

import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** The gates behave the same with the build cache on, including when the tests they read come from the cache. */
class BuildCacheTest {

    @TempDir lateinit var dir: File

    private val withCache = arrayOf("--build-cache", *SKIP_FORMATTING)

    private fun library(): FixtureBuild =
        FixtureBuild(dir)
            .settings("lib")
            .write("lib/build.gradle.kts", """plugins { id("sca.java-conventions") }""")
            .write(
                "lib/src/main/java/dev/stablecoin/agent/Calc.java",
                """
                package dev.stablecoin.agent;

                public class Calc {
                    public int sign(int x) {
                        return x > 0 ? 1 : 0;
                    }

                    public int two() {
                        return 2;
                    }
                }
                """,
            )

    private fun FixtureBuild.withLibraryTest(body: String): FixtureBuild =
        write(
            "lib/src/test/java/dev/stablecoin/agent/CalcTest.java",
            """
            package dev.stablecoin.agent;

            import static org.assertj.core.api.Assertions.assertThat;

            import org.junit.jupiter.api.Test;

            class CalcTest {
                @Test
                void shouldCompute() {
                    var calc = new Calc();
                    $body
                }
            }
            """,
        )

    private fun deployable(): FixtureBuild =
        FixtureBuild(dir)
            .settings("app")
            .write("app/build.gradle.kts", "plugins {\nid(\"sca.spring-boot-deployable\")\nid(\"sca.evaluation-test\")\n}")
            .write(
                "app/src/main/java/dev/stablecoin/agent/FixtureApplication.java",
                """
                package dev.stablecoin.agent;

                public class FixtureApplication {
                    public static void main(String[] args) {}
                }
                """,
            )

    @Test
    fun shouldStillFailCoverageGateWhenTestsComeFromCache() {
        val build = library().withLibraryTest("assertThat(calc.sign(1)).isEqualTo(1);")
        build.fails(":lib:check", *withCache)
        build.deleteBuildDir("lib")

        val result = build.fails(":lib:check", *withCache)

        assertThat(result.task(":lib:test")?.outcome).isEqualTo(TaskOutcome.FROM_CACHE)
        assertThat(result.task(":lib:jacocoTestCoverageVerification")?.outcome).isEqualTo(TaskOutcome.FAILED)
    }

    @Test
    fun shouldStillPassCoverageGateWhenTestsComeFromCache() {
        val build =
            library()
                .withLibraryTest(
                    "assertThat(calc.sign(1)).isEqualTo(1); assertThat(calc.sign(0)).isEqualTo(0);" +
                        " assertThat(calc.two()).isEqualTo(2);",
                )
        build.succeeds(":lib:check", *withCache)
        build.deleteBuildDir("lib")

        val result = build.succeeds(":lib:check", *withCache)

        assertThat(result.task(":lib:test")?.outcome).isEqualTo(TaskOutcome.FROM_CACHE)
        // A passed verification of the same inputs may itself come from the cache; either way the gate passed.
        assertThat(result.task(":lib:jacocoTestCoverageVerification")?.outcome)
            .isIn(TaskOutcome.SUCCESS, TaskOutcome.FROM_CACHE)
    }

    @Test
    fun shouldFailCoverageGateTwiceWhenCodeHasNoTests() {
        val build = library()
        build.fails(":lib:check", *withCache)

        val result = build.fails(":lib:check", *withCache)

        assertThat(result.task(":lib:jacocoTestCoverageVerification")?.outcome).isEqualTo(TaskOutcome.FAILED)
    }

    @Test
    fun shouldPassBuildWithEmptyTiersWhenOutputsComeFromCache() {
        val build = deployable()
        build.succeeds("build", *withCache)
        build.deleteBuildDir("app")

        val result = build.succeeds("build", *withCache)

        assertThat(result.task(":app:compileJava")?.outcome).isEqualTo(TaskOutcome.FROM_CACHE)
        assertThat(result.task(":app:build")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }

    @Test
    fun shouldRunEvaluationTestEveryTimeItIsAskedFor() {
        val build =
            deployable()
                .write(
                    "app/src/evaluation-test/java/dev/stablecoin/agent/ScoringEvaluationTest.java",
                    """
                    package dev.stablecoin.agent;

                    import org.junit.jupiter.api.Tag;
                    import org.junit.jupiter.api.Test;

                    @Tag("evaluation")
                    class ScoringEvaluationTest {
                        @Test
                        void shouldScore() {}
                    }
                    """,
                )
        build.succeeds("evaluationTest", *withCache)

        val again = build.succeeds("evaluationTest", *withCache)
        build.deleteBuildDir("app")
        val afterClean = build.succeeds("evaluationTest", *withCache)

        assertThat(again.task(":app:evaluationTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(afterClean.task(":app:evaluationTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }
}
