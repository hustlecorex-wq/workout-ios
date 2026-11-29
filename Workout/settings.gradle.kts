// The Workout iPhone app's Kotlin half. One module, `shared`: the domain, the Room
// database, sync and the whole Compose UI, compiled for iPhone (iosArm64,
// iosSimulatorArm64) and for a desktop JVM window that is only there so the UI and
// the tests can run on the Windows PC that has no Xcode.
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com[.]android.*")
                includeGroupByRegex("com[.]google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com[.]android.*")
                includeGroupByRegex("com[.]google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "Workout"
include(":shared")
