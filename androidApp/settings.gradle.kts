pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

val useSharedSource = providers.gradleProperty("useSharedSource").orNull?.toBooleanStrict() ?: false

dependencyResolutionManagement {
    // 独立消费时可使用随 SDK 交付的同版目录快照。
    versionCatalogs {
        create("libs") {
            from(files(providers.gradleProperty("versionCatalog").getOrElse("../gradle/lazynotes.versions.toml")))
        }
    }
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
