pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

val useSharedSource = providers.gradleProperty("useSharedSource").orNull?.toBooleanStrict() ?: false

dependencyResolutionManagement {
    // 应用依赖由本工程的 libs 自动导入。旧快照中的同名依赖不会覆盖应用版本。
    versionCatalogs {
        create("sdk") {
            from(files(providers.gradleProperty("versionCatalog").getOrElse("../gradle/sdk.versions.toml")))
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
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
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
