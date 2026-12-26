pluginManagement {
    repositories {
        if (providers.gradleProperty("ohos").orNull == "true") {
            maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// 在解析项目插件前选择编译器，避免 SKIE 和 CPF 进入同一构建。
val buildOhos = providers.gradleProperty("ohos").orNull == "true"

dependencyResolutionManagement {
    versionCatalogs {
        // Gradle 会自动加载 libs.versions.toml，使用两个显式文件名保证每次只解析一套工具链。
        create("libs") {
            from(files(if (buildOhos) "gradle/ohos.versions.toml" else "gradle/kmp.versions.toml"))
        }
        if (!buildOhos) {
            create("sdk") {
                from(files(providers.gradleProperty("versionCatalog").getOrElse("../gradle/sdk.versions.toml")))
            }
        }
    }
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (buildOhos) {
            maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "LazyNotesShared"
include(":shared")
if (buildOhos) {
    rootProject.buildFileName = "build.ohos.gradle.kts"
    project(":shared").buildFileName = "build.ohos.gradle.kts"
}
