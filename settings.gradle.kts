pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // GitHub runners may be throttled by Maven Central on large Robolectric downloads.
        if (System.getenv("GITHUB_ACTIONS") == "true") {
            maven("https://maven-central.storage-download.googleapis.com/maven2") {
                content { includeGroup("org.robolectric") }
            }
        }
        mavenCentral()
    }
}
rootProject.name = "MedTrack"
include(":app", ":core:model", ":core:database", ":core:designsystem", ":data", ":feature:main")
