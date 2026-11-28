package dev.stablecoin.agent.buildlogic

/** The module dependency rules from ADR 0019 and project-structure.md §1, in one table. */
object ModuleRules {

    data class ForbiddenProjects(val from: String, val forbidden: Set<String>, val reason: String)

    val forbiddenProjects =
        listOf(
            ForbiddenProjects(":ingester", setOf(":answering", ":answering-api"), "the ingester never depends on Answering (ADR 0019)"),
            ForbiddenProjects(":ingester-api", setOf(":answering-api"), "the -api modules do not depend on each other"),
            ForbiddenProjects(":answering-api", setOf(":ingester-api"), "the -api modules do not depend on each other"),
        )

    /** Modules that must have no Spring Boot module on their classpaths. A platform (BOM) import is allowed. */
    val springBootFree = setOf(":ingester-api", ":answering-api")

    const val SPRING_BOOT_GROUP = "org.springframework.boot"
    const val SPRING_BOOT_FREE_REASON = "the -api modules stay free of Spring Boot"

    /** Classpaths checked for Spring Boot, where they exist. */
    val checkedClasspaths =
        listOf("compileClasspath", "runtimeClasspath", "testFixturesCompileClasspath", "testFixturesRuntimeClasspath")
}
