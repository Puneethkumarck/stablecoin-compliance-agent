// The evaluation suite: scores Answers with the real model, so only `./gradlew evaluationTest` runs it.
// It is never attached to test, check or build, and it passes while the Test set is still empty (design D4).
plugins {
    id("sca.spring-boot-deployable")
}

testing {
    suites {
        register<JvmTestSuite>("evaluationTest") {
            sources {
                java.setSrcDirs(listOf("src/evaluation-test/java"))
                resources.setSrcDirs(listOf("src/evaluation-test/resources"))
            }
            targets.all {
                testTask.configure {
                    useJUnitPlatform { includeTags("evaluation") }
                    failOnNoDiscoveredTests = false
                    // It scores with the real model, which is no Gradle input, so a cached or up-to-date
                    // result would skip scoring a change (system design §19). It runs whenever it is asked for.
                    outputs.cacheIf("The evaluation suite scores with the real model") { false }
                    outputs.upToDateWhen { false }
                }
            }
        }
    }
}
