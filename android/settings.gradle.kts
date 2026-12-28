pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://maven.mozilla.org/maven2/")
        }
    }
}

rootProject.name = "KronoBrowser"
include(":app")
include(":core:designsystem")
include(":core:engine")
include(":core:runtime")
include(":core:extensions")
include(":core:downloader")
include(":core:storage")
include(":feature:tabs")
include(":feature:tasks")
include(":feature:extensions")
include(":feature:downloads")
include(":feature:ai")
include(":feature:izydownloader")
