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

rootProject.name = "Netzgram"

include(":app")
include(":core:model")
include(":core:tdlib")
include(":core:database")
include(":core:designsystem")
include(":feature:auth")
include(":feature:chats")
include(":feature:chat")
include(":feature:media")
include(":feature:settings")
