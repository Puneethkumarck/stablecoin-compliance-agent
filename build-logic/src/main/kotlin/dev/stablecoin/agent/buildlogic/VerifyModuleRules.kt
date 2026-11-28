package dev.stablecoin.agent.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction

/**
 * Fails when this module breaks a module rule. Its inputs are captured as plain strings when the module is
 * configured, so the task never reads another project's model and stays configuration-cache compatible.
 */
abstract class VerifyModuleRules : DefaultTask() {

    @get:Input abstract val modulePath: Property<String>

    /** Declared project dependencies, as `configuration|:project-path`. */
    @get:Input abstract val projectDependencies: ListProperty<String>

    /** Resolved non-platform components in the Spring Boot group, as `classpath|group:name`. */
    @get:Input abstract val springBootComponents: ListProperty<String>

    @TaskAction
    fun verify() {
        val module = modulePath.get()
        val violations = mutableListOf<String>()

        ModuleRules.forbiddenProjects
            .filter { it.from == module }
            .forEach { rule ->
                projectDependencies.get()
                    .map { it.split("|") }
                    .filter { (_, target) -> target in rule.forbidden }
                    .forEach { (configuration, target) -> violations += "$module → $target ($configuration): ${rule.reason}" }
            }

        if (module in ModuleRules.springBootFree) {
            springBootComponents.get()
                .map { it.split("|") }
                .forEach { (classpath, component) ->
                    violations += "$module → $component ($classpath): ${ModuleRules.SPRING_BOOT_FREE_REASON}"
                }
        }

        if (violations.isNotEmpty()) {
            throw GradleException("Module rules violated:\n" + violations.distinct().joinToString("\n") { "  $it" })
        }
    }
}
