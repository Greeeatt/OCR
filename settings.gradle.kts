pluginManagement {
    repositories {
        google()
        // Google-hosted mirror avoids Maven Central 429 responses from shared CI runner IPs.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Mirror is intentionally before Maven Central; Maven Central remains a fallback.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        maven("https://jitpack.io")
    }
}
rootProject.name = "LensText"
include(":app")
