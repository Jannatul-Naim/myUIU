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

rootProject.name = "myUIU"

// shared     – all app logic and screens (Kotlin Multiplatform + Compose Multiplatform)
// androidApp – Android entry point (APK)
// desktopApp – Windows/desktop entry point (EXE)
include(":shared", ":androidApp", ":desktopApp")
