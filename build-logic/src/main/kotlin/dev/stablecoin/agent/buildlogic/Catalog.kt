package dev.stablecoin.agent.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.the

/** Reads versions from the consuming build's `libs` catalog, so every version stays pinned in one place. */
fun Project.catalogVersion(alias: String): String =
    the<VersionCatalogsExtension>()
        .named("libs")
        .findVersion(alias)
        .orElseThrow { GradleException("Version '$alias' is missing from gradle/libs.versions.toml") }
        .requiredVersion

fun Project.catalogLibrary(alias: String): Any =
    the<VersionCatalogsExtension>()
        .named("libs")
        .findLibrary(alias)
        .orElseThrow { GradleException("Library '$alias' is missing from gradle/libs.versions.toml") }
        .get()
