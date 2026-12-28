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

rootProject.name = "finwatch"
// :app is the Wear OS app, :mobile the phone app with Android Auto support;
// :core holds the Jellyfin session code both share.
include(":app", ":core", ":mobile")
