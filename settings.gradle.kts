pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

rootProject.name = "OpenRA2"

include(
    "openra2-core",
    "openra2-assets",
    "openra2-simulation",
    "openra2-renderer",
    "openra2-client",
    "openra2-mod",
    "openra2-tools",
    "mods:yr",
)
