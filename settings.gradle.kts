pluginManagement {
    includeBuild("build-logic")
}

plugins {
    // Settings plugins cannot read the version catalog, so this one version is pinned here (recorded in PRD §9).
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "stablecoin-agent"

// Two deployables, each in its own folder with its app module and its -api contract module (ADR 0019).
val modules = listOf(":ingester:ingester-app", ":ingester:ingester-api", ":answering:answering-app", ":answering:answering-api")
include(modules)

// Gradle configures a missing module folder as an empty project, which builds green with nothing in it.
modules.map { project(it) }.forEach { module ->
    check(module.projectDir.resolve("build.gradle.kts").isFile) {
        "Module ${module.path} has no build.gradle.kts in ${module.projectDir}. Was its folder moved or renamed?"
    }
}
