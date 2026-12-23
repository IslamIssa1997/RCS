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
        // libxposed:api resolves from Maven Central at
        // https://repo.maven.apache.org/maven2/io/github/libxposed/
        // NOT the GitHub Packages mirror.
        mavenCentral()
    }
}

rootProject.name = "RcsUnblock"
include(":app")
