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
rootProject.name = "magnum-pa"
include(":app")

// Kit graphisme commun (sous-module Git) : couleurs, police, composants.
include(":kit-base")
project(":kit-base").projectDir = file("kit-graphisme-app/kit-base")
include(":kit-compose")
project(":kit-compose").projectDir = file("kit-graphisme-app/kit-compose")
include(":kit-code")
project(":kit-code").projectDir = file("kit-graphisme-app/kit-code")
include(":kit-nextcloud")
project(":kit-nextcloud").projectDir = file("kit-graphisme-app/kit-nextcloud")
