plugins {
    id("tabkeeper.java-library")
}

dependencies {
    api(libs.grpc.api)
    api(libs.spring.security.oauth2.jose)
    implementation(libs.spring.boot.core)
    implementation(libs.spring.context)
}
