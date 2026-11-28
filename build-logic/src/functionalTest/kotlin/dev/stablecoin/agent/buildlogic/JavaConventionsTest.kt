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
