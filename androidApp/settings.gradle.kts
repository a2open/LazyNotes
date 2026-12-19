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

rootProject.name = "LazyNotesAndroid"
include(":app")

// v0.1 本地联调：由独立的 KMP 构建提供依赖，无需先发布 Maven 包。
includeBuild("../shared") {
    dependencySubstitution {
        substitute(module("com.lazynotes:shared")).using(project(":shared"))
    }
}
