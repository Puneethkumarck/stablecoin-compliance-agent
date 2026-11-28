package dev.stablecoin.agent.buildlogic

import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class TierCoverageTest {

    @TempDir lateinit var dir: File

    private fun deployableWithGreeter(): FixtureBuild =
        FixtureBuild(dir)
            .settings("app")
            .write(
                "app/build.gradle.kts",
                """
                plugins {
                    id("sca.spring-boot-deployable")
                    id("sca.evaluation-test")
                }
                """,
            )
            .write(
                "app/src/main/java/dev/stablecoin/agent/FixtureApplication.java",
                """
                package dev.stablecoin.agent;

                public class FixtureApplication {
                    public static void main(String[] args) {}
                }
                """,
            )
            .write(
                "app/src/main/java/dev/stablecoin/agent/Greeter.java",
                """
                package dev.stablecoin.agent;

                public class Greeter {
                    public String greet(boolean formal) {
                        return formal ? "Good day" : "Hi";
                    }
                }
                """,
            )

    private fun FixtureBuild.greeterTestIn(sourceSet: String, name: String, tag: String = ""): FixtureBuild =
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
                void shouldGreet() {
                    assertThat(new Greeter().greet(true)).isEqualTo("Good day");
                    assertThat(new Greeter().greet(false)).isEqualTo("Hi");
                }
            }
            """,
        )

    @Test
    fun shouldCountIntegrationTestCoverage() {
        val build = deployableWithGreeter().greeterTestIn("integration-test", "GreeterIT")

        val result = build.succeeds("check", *SKIP_FORMATTING)

        assertThat(result.task(":app:jacocoTestCoverageVerification")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }

    @Test
    fun shouldNotCountEvaluationTestCoverage() {
        val build = deployableWithGreeter().greeterTestIn("evaluation-test", "GreeterEvaluationTest", tag = "evaluation")

        val result = build.fails("evaluationTest", "check", *SKIP_FORMATTING)

        assertThat(result.task(":app:evaluationTest")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(result.output).contains("lines covered ratio is 0.00, but expected minimum is 0.80")
    }
}
