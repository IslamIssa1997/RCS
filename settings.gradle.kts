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
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        // libxposed:api comes only from Maven Central — never the GitHub Packages mirror.
        mavenCentral {
            content {
                includeGroup("io.github.libxposed")
            }
        }
    }
}

rootProject.name = "RcsUnblock"
include(":app")
