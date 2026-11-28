package dev.stablecoin.agent.buildlogic

import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ConventionsSmokeTest {

    @TempDir lateinit var dir: File

    @Test
    fun shouldApplyConventionsToEmptyFixture() {
        val build =
            FixtureBuild(dir)
                .settings("lib", "app")
                .write("lib/build.gradle.kts", """plugins { id("sca.api-library") }""")
                .write("app/build.gradle.kts", """plugins { id("sca.spring-boot-deployable") }""")

        val result = build.succeeds("help")

        assertThat(result.task(":help")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    }
}
