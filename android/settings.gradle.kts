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
    }
}

rootProject.name = "GorillaTimer"

include(":core")
// The Android app needs the Android SDK. Set -PcoreOnly=true to build and test only the
// pure-Kotlin timer engine on a machine without it.
if (providers.gradleProperty("coreOnly").orNull != "true") {
    include(":app")
}
