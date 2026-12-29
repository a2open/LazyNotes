pluginManagement {
    repositories {
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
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
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
    }
}

rootProject.name = "LazyNotesOhosShared"
include(":shared")
// 让 IDE 直接以真实源码目录为模块根，Project 视图可展开 shared/src。
project(":shared").apply {
    projectDir = file("../shared/shared")
    buildFileName = "../../ohosShared/shared/build.gradle.kts"
}
