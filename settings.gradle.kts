pluginManagement {
    includeBuild("gradle/build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS

    repositories {
        mavenCentral()
    }
}

rootProject.name = "tabkeeper"

include(
    // Contracts
    "contracts:user-contracts",
    "contracts:group-contracts",
    "contracts:expense-contracts",

    // Infra
    "infra:gateway",
    "infra:discovery",
    "infra:config-server",

    // Microservices
    "services:expense-service",
    "services:group-service",
    "services:notification-service",
    "services:user-service",

    // Shared
    "shared:security",
    "shared:utils",
    "shared:grpc-utils",
    "shared:notification-commons"
)
