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

rootProject.name = "s-apps"

include(":core-design")
include(":apps:clock")
include(":apps:notes")
include(":apps:files")
include(":apps:gallery")
include(":apps:recorder")
include(":apps:pdf")
include(":apps:calculator")
include(":apps:music")
include(":apps:contacts")
include(":apps:tools")
include(":apps:calendar")
