plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.spring.boot.gradle.plugin)
    implementation(libs.spring.dependency.management.plugin)
    implementation(libs.spotless.gradle.plugin)
}

// The fixture builds compile with Java 25 without downloading it again into TestKit's own Gradle home:
// the JDK this build resolves is handed to each fixture as its only toolchain installation.
val jdk25 = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
val versionCatalog = layout.projectDirectory.file("../gradle/libs.versions.toml")

testing {
    suites {
        register<JvmTestSuite>("functionalTest") {
            useJUnitJupiter()
            dependencies {
                implementation(gradleTestKit())
                implementation(platform(libs.spring.boot.dependencies))
                implementation("org.assertj:assertj-core")
            }
            targets.all {
                testTask.configure {
                    shouldRunAfter(tasks.test)
                    // Each fixture is its own build in its own folder, so the fixtures run two at a time (#51).
                    maxParallelForks = 2
                    inputs.file(versionCatalog)
                    jvmArgumentProviders.add(
                        CommandLineArgumentProvider {
                            listOf(
                                "-Dsca.jdk25=${jdk25.get().metadata.installationPath.asFile.absolutePath}",
                                "-Dsca.catalog=${versionCatalog.asFile.absolutePath}",
                            )
                        },
                    )
                }
            }
        }
    }
}

gradlePlugin {
    testSourceSets(sourceSets["functionalTest"])
}

tasks.check {
    dependsOn(testing.suites.named("functionalTest"))
}
