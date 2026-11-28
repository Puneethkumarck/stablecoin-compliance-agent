package dev.stablecoin.agent.buildlogic

/** The module dependency rules from ADR 0019 and project-structure.md §1, in one table. */
object ModuleRules {

    data class ForbiddenProjects(val from: String, val forbidden: Set<String>, val reason: String)

    const val INGESTER_APP = ":ingester:ingester-app"
    const val INGESTER_API = ":ingester:ingester-api"
    const val ANSWERING_APP = ":answering:answering-app"
    const val ANSWERING_API = ":answering:answering-api"

    val forbiddenProjects =
        listOf(
            ForbiddenProjects(INGESTER_APP, setOf(ANSWERING_APP, ANSWERING_API), "the ingester never depends on Answering (ADR 0019)"),
            ForbiddenProjects(INGESTER_API, setOf(ANSWERING_APP), "the ingester never depends on Answering (ADR 0019)"),
            ForbiddenProjects(INGESTER_API, setOf(ANSWERING_API), "the -api modules do not depend on each other"),
            ForbiddenProjects(ANSWERING_API, setOf(INGESTER_API), "the -api modules do not depend on each other"),
        )

    /** Modules that must have no Spring Boot module on their classpaths. A platform (BOM) import is allowed. */
    val springBootFree = setOf(INGESTER_API, ANSWERING_API)

    const val SPRING_BOOT_GROUP = "org.springframework.boot"
    const val SPRING_BOOT_FREE_REASON = "the -api modules stay free of Spring Boot"

    /** Classpaths checked for Spring Boot, where they exist. */
    val checkedClasspaths =
        listOf("compileClasspath", "runtimeClasspath", "testFixturesCompileClasspath", "testFixturesRuntimeClasspath")
}
