pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // 独立消费时可使用随 SDK 交付的同版目录快照。
    versionCatalogs {
        create("libs") {
            from(files(providers.gradleProperty("versionCatalog").getOrElse("../gradle/lazynotes.versions.toml")))
        }
    }
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "LazyNotesShared"
include(":shared")
