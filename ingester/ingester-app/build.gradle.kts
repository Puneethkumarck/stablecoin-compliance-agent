// The ingester deployable: fetches, archives and parses official texts and publishes events. It serves no API (ADR 0019).
plugins {
    id("sca.spring-boot-deployable")
}

dependencies {
    implementation(project(":ingester:ingester-api"))
    implementation("org.springframework.boot:spring-boot-starter")

    testImplementation(libs.archunit)
}
