// The Answering deployable: holds and serves the Library, and is the only service with an API (ADR 0019).
plugins {
    id("sca.spring-boot-deployable")
    id("sca.evaluation-test")
}

dependencies {
    implementation(project(":ingester-api"))
    implementation(project(":answering-api"))
    implementation("org.springframework.boot:spring-boot-starter")

    testImplementation(libs.archunit)
}
