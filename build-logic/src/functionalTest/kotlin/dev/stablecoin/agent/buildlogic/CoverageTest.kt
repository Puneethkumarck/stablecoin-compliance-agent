package dev.stablecoin.agent.buildlogic

import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class CoverageTest {

    @TempDir lateinit var dir: File

    private fun fixture(): FixtureBuild =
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

                    public int three() {
                        return 3;
                    }
                }
                """,
            )

    private fun FixtureBuild.withTest(body: String): FixtureBuild =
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

    @Test
    fun shouldFailCheckWhenLineCoverageBelow80() {
        val build = fixture().withTest("assertThat(calc.sign(1)).isEqualTo(1); assertThat(calc.sign(0)).isEqualTo(0);")

        val result = build.fails(":lib:check", *SKIP_FORMATTING)

        assertThat(result.task(":lib:jacocoTestCoverageVerification")?.outcome).isEqualTo(TaskOutcome.FAILED)
        assertThat(result.output).contains("lines covered ratio is 0.50, but expected minimum is 0.8")
    }

    @Test
    fun shouldFailCheckWhenBranchCoverageBelow70() {
        val build =
            fixture()
                .withTest(
                    "assertThat(calc.sign(1)).isEqualTo(1); assertThat(calc.two()).isEqualTo(2); assertThat(calc.three()).isEqualTo(3);",
                )

        val result = build.fails(":lib:check", *SKIP_FORMATTING)

        assertThat(result.task(":lib:jacocoTestCoverageVerification")?.outcome).isEqualTo(TaskOutcome.FAILED)
        assertThat(result.output).contains("branches covered ratio is 0.50, but expected minimum is 0.7")
    }

    @Test
    fun shouldFailCheckWhenCodeHasNoTests() {
        val build = fixture()

        val result = build.fails(":lib:check", *SKIP_FORMATTING)

        assertThat(result.task(":lib:jacocoTestCoverageVerification")?.outcome).isEqualTo(TaskOutcome.FAILED)
        assertThat(result.output).contains("lines covered ratio is 0.00, but expected minimum is 0.80")
    }

    @Test
    fun shouldPassCheckWhenCoverageMeetsThresholds() {
        val build =
            fixture()
                .withTest(
                    "assertThat(calc.sign(1)).isEqualTo(1); assertThat(calc.sign(0)).isEqualTo(0);" +
                        " assertThat(calc.two()).isEqualTo(2); assertThat(calc.three()).isEqualTo(3);",
                )

        val result = build.succeeds(":lib:check", *SKIP_FORMATTING)

        assertThat(result.task(":lib:jacocoTestCoverageVerification")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }

    @Test
    fun shouldPassCheckForModuleWithNoMeasurableClasses() {
        val build =
            FixtureBuild(dir)
                .settings("app", "api")
                .write("app/build.gradle.kts", """plugins { id("sca.java-conventions") }""")
                .write("api/build.gradle.kts", """plugins { id("sca.java-conventions") }""")
                .write(
                    "app/src/main/java/dev/stablecoin/agent/FixtureApplication.java",
                    """
                    package dev.stablecoin.agent;

                    public class FixtureApplication {
                        public static void main(String[] args) {
                            if (args.length > 0) {
                                System.out.println(args[0]);
                            }
                        }
                    }
                    """,
                )
                .write(
                    "app/src/test/java/dev/stablecoin/agent/FixtureApplicationTest.java",
                    """
                    package dev.stablecoin.agent;

                    import static org.assertj.core.api.Assertions.assertThat;

                    import org.junit.jupiter.api.Test;

                    class FixtureApplicationTest {
                        @Test
                        void shouldHaveEntryPoint() {
                            assertThat(FixtureApplication.class).isNotNull();
                        }
                    }
                    """,
                )

        val result = build.succeeds("check", *SKIP_FORMATTING)

        assertThat(result.task(":app:check")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(result.task(":api:check")?.outcome).isIn(TaskOutcome.SUCCESS, TaskOutcome.UP_TO_DATE)
    }
}
