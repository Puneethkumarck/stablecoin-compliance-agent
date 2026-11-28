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

include("ingester", "ingester-api", "answering", "answering-api")
