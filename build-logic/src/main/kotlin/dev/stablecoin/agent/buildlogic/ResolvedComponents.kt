package dev.stablecoin.agent.buildlogic

import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

/** Every module component reached through a non-platform dependency, as `group:name`. */
fun ResolvedComponentResult.nonPlatformModules(): Set<String> {
    val found = mutableSetOf<String>()
    val visited = mutableSetOf<ResolvedComponentResult>()

    fun walk(component: ResolvedComponentResult) {
        if (!visited.add(component)) return
        component.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { edge ->
            val isPlatform =
                edge.resolvedVariant.attributes.keySet()
                    .firstOrNull { it.name == "org.gradle.category" }
                    ?.let { edge.resolvedVariant.attributes.getAttribute(it).toString() } in setOf("platform", "enforced-platform")
            if (isPlatform) return@forEach
            val id = edge.selected.id
            if (id is ModuleComponentIdentifier) found += "${id.group}:${id.module}"
            walk(edge.selected)
        }
    }

    walk(this)
    return found
}
