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
                }
            }
        }
    }
}
