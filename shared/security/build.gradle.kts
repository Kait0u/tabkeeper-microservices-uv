plugins {
    id("tabkeeper.java-library")
}

dependencies {
    implementation(platform(libs.spring.cloud.bom))
    implementation(project(":contracts:user-contracts"))
    implementation(libs.spring.cloud.commons)
    implementation(libs.slf4j.api)
    api(libs.grpc.api)
    api(libs.spring.security.oauth2.jose)
    implementation(libs.spring.boot.core)
    implementation(libs.spring.context)
}
