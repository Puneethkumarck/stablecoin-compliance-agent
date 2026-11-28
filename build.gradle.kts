plugins {
    base
}

// The convention plugins' own functional tests run as part of the root check (design D8).
tasks.check {
    dependsOn(gradle.includedBuild("build-logic").task(":check"))
}
