pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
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
        google()
        mavenCentral()
    }
}

rootProject.name = "AirLink"

include(":app")
include(":domain")
include(":data")
include(":designsystem")

include(":core:bluetooth")
include(":core:wifi")
include(":core:crypto")
include(":core:sockets")
include(":core:storage")
include(":core:notification")
include(":core:permissions")
include(":core:logging")

include(":feature:discovery")
include(":feature:transfer")
include(":feature:receive")
include(":feature:history")
include(":feature:settings")
include(":feature:pairing")
include(":feature:qr")
include(":feature:profile")
