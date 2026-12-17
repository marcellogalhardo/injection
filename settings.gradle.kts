pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "injection"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":injection-core")
include(":injection-compose")
include(":benchmarks")
