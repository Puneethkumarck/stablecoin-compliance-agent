package dev.stablecoin.agent.buildlogic

import java.io.File
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner

/** Fixture sources are written for the behaviour under test, not formatting, which JavaConventionsTest covers. */
val SKIP_FORMATTING = arrayOf("-x", "spotlessCheck")

/**
 * A throwaway Gradle build in a temporary directory that applies the convention plugins under test.
 * It uses the real version catalog and the JDK 25 the main build resolved, so it tests the pinned versions.
 */
class FixtureBuild(val dir: File) {

    init {
        write("gradle/libs.versions.toml", File(System.getProperty("sca.catalog")).readText())
        write(
            "gradle.properties",
            """
            org.gradle.java.installations.paths=${System.getProperty("sca.jdk25")}
            org.gradle.java.installations.auto-download=false
            org.gradle.java.installations.auto-detect=false
            """.trimIndent(),
        )
    }

    fun settings(vararg modules: String): FixtureBuild =
        write(
            "settings.gradle.kts",
            """
            dependencyResolutionManagement {
                repositories { mavenCentral() }
            }
            rootProject.name = "fixture"
            // Each fixture has its own local build cache: TestKit shares one Gradle home between tests.
            buildCache { local { directory = file(".build-cache") } }
            ${modules.joinToString("\n") { "include(\"$it\")" }}
            """.trimIndent(),
        )

    fun write(path: String, content: String): FixtureBuild {
        val file = dir.resolve(path)
        file.parentFile.mkdirs()
        file.writeText(content.trimIndent() + "\n")
        return this
    }

    fun delete(path: String): FixtureBuild {
        dir.resolve(path).delete()
        return this
    }

    /** Removes a module's build output, so the next build must run or restore every task. */
    fun deleteBuildDir(module: String): FixtureBuild {
        check(dir.resolve(module).resolve("build").deleteRecursively()) { "Could not delete $module/build" }
        return this
    }

    fun succeeds(vararg args: String): BuildResult = runner(*args).build()

    fun fails(vararg args: String): BuildResult = runner(*args).buildAndFail()

    private fun runner(vararg args: String): GradleRunner =
        GradleRunner.create()
            .withProjectDir(dir)
            .withPluginClasspath()
            .withEnvironment(environmentWithoutApiKeys())
            .withArguments(*args, "--stacktrace")
            .forwardOutput()

    private fun environmentWithoutApiKeys(): Map<String, String> =
        System.getenv().filterKeys { !it.endsWith("_API_KEY") }
}
