plugins {
    id("tabkeeper.spring-application")
}

dependencies {
    implementation(libs.spring.cloud.config.server)
    implementation(libs.spring.boot.actuator)
}