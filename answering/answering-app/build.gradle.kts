// The Answering deployable: holds and serves the Library, and is the only service with an API (ADR 0019).
plugins {
    id("sca.spring-boot-deployable")
    id("sca.evaluation-test")
}

dependencies {
    implementation(project(":answering:answering-api"))
    implementation(project(":ingester:ingester-api"))
    implementation("org.springframework.boot:spring-boot-starter")

    testImplementation(libs.archunit)
}
