// The module dependency rules (design D2), checked by each module's own check.
import dev.stablecoin.agent.buildlogic.ModuleRules
import dev.stablecoin.agent.buildlogic.VerifyModuleRules
import dev.stablecoin.agent.buildlogic.nonPlatformModules

plugins {
    base
}

val verifyModuleRules =
    tasks.register<VerifyModuleRules>("verifyModuleRules") {
        group = "verification"
        description = "Fails when this module breaks a module dependency rule."
        modulePath = project.path
        projectDependencies.set(
            provider {
                configurations.flatMap { configuration ->
                    configuration.dependencies.withType<ProjectDependency>().map { "${configuration.name}|${it.path}" }
                }
            },
        )
        if (project.path in ModuleRules.springBootFree) {
            ModuleRules.checkedClasspaths.forEach { classpath ->
                springBootComponents.addAll(
                    provider { configurations.findByName(classpath) }
                        .flatMap { it.incoming.resolutionResult.rootComponent }
                        .map { root ->
                            root.nonPlatformModules()
                                .filter { it.startsWith("${ModuleRules.SPRING_BOOT_GROUP}:") }
                                .map { "$classpath|$it" }
                        },
                )
            }
        }
    }

tasks.named("check") {
    dependsOn(verifyModuleRules)
}
