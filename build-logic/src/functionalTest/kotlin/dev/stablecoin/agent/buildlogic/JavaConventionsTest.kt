package dev.stablecoin.agent.buildlogic

import java.io.DataInputStream
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class JavaConventionsTest {

    @TempDir lateinit var dir: File

    private fun fixture(): FixtureBuild =
        FixtureBuild(dir).settings("lib").write("lib/build.gradle.kts", """plugins { id("sca.java-conventions") }""")

    @Test
    fun shouldCompileWithJava25() {
        val build =
            fixture()
                .write(
                    "lib/src/main/java/dev/stablecoin/agent/Sample.java",
                    """
                    package dev.stablecoin.agent;

                    public class Sample {}
                    """,
                )

        build.succeeds(":lib:compileJava")

        val classFile = dir.resolve("lib/build/classes/java/main/dev/stablecoin/agent/Sample.class")
        val majorVersion =
            DataInputStream(classFile.inputStream()).use {
                it.skipBytes(6)
                it.readUnsignedShort()
            }
        assertThat(majorVersion).isEqualTo(69)
    }

    @Test
    fun shouldFailCheckOnUnformattedJava() {
        val build =
            fixture()
                .write(
                    "lib/src/test/java/dev/stablecoin/agent/Ugly.java",
                    """
                    package dev.stablecoin.agent;
                    public class Ugly {   int   x ;  }
                    """,
                )

        val result = build.fails(":lib:check", "--continue")

        assertThat(result.task(":lib:spotlessJavaCheck")?.outcome).isEqualTo(TaskOutcome.FAILED)
        assertThat(result.output).contains("Ugly.java")
    }

    @Test
    fun shouldFailCheckOnFullyQualifiedTypeName() {
        val build =
            fixture()
                .write(
                    "lib/src/main/java/dev/stablecoin/agent/Qualified.java",
                    """
                    package dev.stablecoin.agent;

                    public class Qualified {
                        private final java.util.List<String> names = java.util.List.of();
                    }
                    """,
                )

        val result = build.fails(":lib:spotlessCheck")

        assertThat(result.task(":lib:spotlessJavaCheck")?.outcome).isEqualTo(TaskOutcome.FAILED)
        assertThat(result.output).contains("Qualified.java")
    }

    @Test
    fun shouldFailCheckOnUnusedImport() {
        val build =
            fixture()
                .write(
                    "lib/src/main/java/dev/stablecoin/agent/Unused.java",
                    """
                    package dev.stablecoin.agent;

                    import java.util.List;

                    public class Unused {}
                    """,
                )

        val result = build.fails(":lib:spotlessCheck")

        assertThat(result.task(":lib:spotlessJavaCheck")?.outcome).isEqualTo(TaskOutcome.FAILED)
        assertThat(result.output).contains("Unused.java")
    }

    @Test
    fun shouldImportFullyQualifiedTypesOnSpotlessApply() {
        val build =
            fixture()
                .write(
                    "lib/src/main/java/dev/stablecoin/agent/Qualified.java",
                    """
                    package dev.stablecoin.agent;

                    public class Qualified {
                        private final java.util.List<String> names = java.util.List.of();
                    }
                    """,
                )

        build.succeeds(":lib:spotlessApply")
        build.succeeds(":lib:spotlessCheck", ":lib:compileJava")

        val source = dir.resolve("lib/src/main/java/dev/stablecoin/agent/Qualified.java").readText()
        assertThat(source).contains("import java.util.List;").doesNotContain("java.util.List<").doesNotContain("java.util.List.of")
    }

    @Test
    fun shouldCompileLombokInEverySourceSet() {
        val build =
            fixture()
                .write(
                    "lib/src/main/java/dev/stablecoin/agent/Greeting.java",
                    """
                    package dev.stablecoin.agent;

                    import lombok.Builder;

                    @Builder
                    public record Greeting(String text) {}
                    """,
                )
                .write(
                    "lib/src/test/java/dev/stablecoin/agent/GreetingTest.java",
                    """
                    package dev.stablecoin.agent;

                    import static org.assertj.core.api.Assertions.assertThat;

                    import lombok.SneakyThrows;
                    import org.junit.jupiter.api.Test;

                    class GreetingTest {

                        @Test
                        @SneakyThrows
                        void shouldBuildGreeting() {
                            Thread.sleep(0);
                            assertThat(Greeting.builder().text("hi").build().text()).isEqualTo("hi");
                        }
                    }
                    """,
                )

        val result = build.succeeds(":lib:test", *SKIP_FORMATTING)

        assertThat(result.task(":lib:test")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }

    @Test
    fun shouldPassCheckAfterSpotlessApply() {
        val build =
            fixture()
                .write(
                    "lib/src/main/java/dev/stablecoin/agent/Ugly.java",
                    """
                    package dev.stablecoin.agent;
                    import java.util.List;
                    public class Ugly {   int   x ;  }
                    """,
                )

        build.succeeds(":lib:spotlessApply")
        val result = build.succeeds(":lib:spotlessCheck")

        assertThat(result.task(":lib:spotlessJavaCheck")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        assertThat(dir.resolve("lib/src/main/java/dev/stablecoin/agent/Ugly.java").readText())
            .doesNotContain("import java.util.List")
    }
}
