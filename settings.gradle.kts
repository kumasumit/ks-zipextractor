pluginManagement {
    repositories {
        google()
        mavenCentral()
        // Google's copy of Maven Central, used when Central refuses a CI runner (rate limits).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Google's copy of Maven Central, used when Central refuses a CI runner (rate limits).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
}

rootProject.name = "ks-zipextractor"

// Generic KS-Suite helpers (com.ks:utility*) and the archive engine (com.ks:archive-engine)
// from the pinned ks-utility submodule.
includeBuild("ks-utility/kotlin")
includeBuild("ks-utility/kotlin/archive-engine")

include(":shared")
include(":desktop:mac", ":desktop:windows")
