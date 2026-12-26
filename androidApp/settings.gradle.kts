pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

val useSharedSource = providers.gradleProperty("useSharedSource").orNull?.toBooleanStrict() ?: false

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (!useSharedSource) {
            exclusiveContent {
                forRepository {
                    maven { url = uri(providers.gradleProperty("sharedRepo").getOrElse("../shared/build/repository")) }
                }
                filter { includeGroup("com.lazynotes") }
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "LazyNotesAndroid"
include(":app")

// 源码联调与二进制消费互斥。
if (useSharedSource) {
    includeBuild("../shared") {
        dependencySubstitution {
            substitute(module("com.lazynotes:shared")).using(project(":shared"))
        }
    }
}
