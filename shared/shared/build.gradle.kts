import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
    `maven-publish`
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
    alias(libs.plugins.skie)
}

// 打包 XCFramework 时生成 Swift 模块接口，日常源码构建沿用默认配置。
if (providers.gradleProperty("distributeFramework").orNull == "true") {
    skie {
        build {
            produceDistributableFramework()
        }
    }
}

group = "com.lazynotes"
version = sdk.versions.sharedSdk.get()

// 契约必须指向本模块实际发布的根坐标，避免客户端拿到无法解析的快照。
val sdkModule = sdk.shared.get()
require(sdkModule.group == group && sdkModule.name == name && sdkModule.version == version) {
    "-PversionCatalog 中的 shared 应指向 $group:$name:$version"
}

// 只写入独立本地仓库，便于客户端在没有共享源码时消费。
val sdkRepository = uri(providers.gradleProperty("sharedRepo").getOrElse(rootProject.file("build/repository").path))
publishing.repositories.maven {
    name = "localSdk"
    url = sdkRepository
}

// 根元数据和 Android AAR 都发布成功后才交付快照，旧客户端继续使用已锁定的版本。
tasks.withType<PublishToMavenRepository>().configureEach {
    if (name == "publishAndroidPublicationToLocalSdkRepository") {
        dependsOn("publishKotlinMultiplatformPublicationToLocalSdkRepository")
        // 旧的完整目录可供客户端消费，但不能作为新版本的 SDK 快照再次分发。
        val contract = project.extensions.getByType<VersionCatalogsExtension>().named("sdk")
        require(
            contract.versionAliases == listOf("sharedSdk") && contract.libraryAliases == listOf("shared") &&
                contract.pluginAliases.isEmpty() && contract.bundleAliases.isEmpty()
        ) { "发布时 -PversionCatalog 只能包含 sharedSdk 版本和 shared 坐标" }
        val catalog = providers.gradleProperty("versionCatalog").getOrElse("../gradle/sdk.versions.toml")
        val source = rootProject.file(catalog).toPath()
        val snapshot = file(sdkRepository).toPath().resolve("catalog/${project.version}/sdk.versions.toml")
        doLast {
            Files.createDirectories(snapshot.parent)
            Files.copy(source, snapshot, StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

// 独立构建和未配置的工作区均可运行。仅提取国内站开发环境 ID，原文件不会打包。
val localBinding = providers.fileContents(rootProject.layout.projectDirectory.file("../.cloudbase/project.json"))
val developmentId = localBinding.asText.orElse("").map { text ->
    val config = runCatching { JsonSlurper().parseText(text) as? Map<*, *> }.getOrNull()
    val id = config?.get("envId") as? String
    id?.takeIf {
        config["site"] == "domestic" && it != "your-env-id" && it.matches(Regex("[a-z0-9][a-z0-9-]{0,62}"))
    }.orEmpty()
}
val generateAccountEnvironment = tasks.register("generateAccountEnvironment") {
    description = "根据本地 CloudBase 配置生成共享层的开发环境 ID 常量。"
    val output = layout.buildDirectory.dir("generated/accountEnvironment")
    inputs.property("developmentId", developmentId)
    outputs.dir(output)
    doLast {
        output.get().file("AccountEnvironment.kt").asFile.writeText(
            "package com.lazynotes.shared.account\n\ninternal const val DEVELOPMENT_ENVIRONMENT = \"${developmentId.get()}\"\n"
        )
    }
}

kotlin {
    android {
        namespace = "com.lazynotes.shared"
        compileSdk = 37
        minSdk = 26
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
        withHostTestBuilder {}.configure {}
    }

    val device = iosArm64()
    val simulator = iosSimulatorArm64 {
        // 独立测试程序没有宿主应用，模拟器通过 Mach-O 段读取测试专用钥匙串权限。
        binaries.withType<org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable>().configureEach {
            linkerOpts("-sectcreate", "__TEXT", "__entitlements", project.file("src/iosTest/Test.entitlements").absolutePath)
        }
    }

    listOf(device, simulator).forEach { target ->
        target.binaries.framework {
            baseName = "LazyNotesShared"
            isStatic = true
            binaryOption("bundleId", "com.lazynotes.shared")
        }
    }

    sourceSets {
        // 仅标准 Kotlin 构建需要鸿蒙导出注解的可选声明。
        commonMain.get().kotlin.srcDir("src/standardMain/kotlin")
        commonMain.get().kotlin.srcDir(generateAccountEnvironment)
        commonMain.dependencies {
            implementation(libs.ktor.core)
            implementation(libs.serialization.json)
            implementation(libs.room3.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.coroutines.core)
        }
        androidMain.dependencies {
            implementation(libs.coroutines.core)
            implementation(libs.ktor.okhttp)
        }
        iosMain.dependencies { implementation(libs.ktor.darwin) }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.android.test.runner)
            implementation(kotlin("test-junit"))
        }
        commonTest.dependencies {
            implementation(libs.ktor.mock)
            implementation(libs.coroutines.test)
            implementation(kotlin("test"))
        }
    }
}

dependencies {
    add("kspAndroid", libs.room3.compiler)
    add("kspIosArm64", libs.room3.compiler)
    add("kspIosSimulatorArm64", libs.room3.compiler)
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

// 钥匙串依赖已启动模拟器的安全服务。显式指定设备时复用该设备，不接管开关机。
tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    providers.gradleProperty("iosTestDevice").orNull?.let { id ->
        device.set(id)
        standalone.set(false)
    }
}
