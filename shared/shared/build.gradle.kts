import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.swiftexport.ExperimentalSwiftExportDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `maven-publish`
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
}

group = "com.lazynotes"
version = "0.3.0"

// 只写入独立本地仓库，便于客户端在没有共享源码时消费。
publishing.repositories.maven {
    name = "localSdk"
    url = uri(providers.gradleProperty("sharedRepo").getOrElse(rootProject.file("build/repository").path))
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

    iosArm64()
    iosSimulatorArm64 {
        // 独立测试程序没有宿主应用，模拟器通过 Mach-O 段读取测试专用钥匙串权限。
        binaries.withType<org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable>().configureEach {
            linkerOpts("-sectcreate", "__TEXT", "__entitlements", project.file("src/iosTest/Test.entitlements").absolutePath)
        }
    }

    export {
        @OptIn(ExperimentalSwiftExportDsl::class)
        swift {
            moduleName.set("LazyNotesShared")
            // 省略包名前缀，让 Swift 直接引用 TimelinePreview 和 TimelineSnapshot。
            rootPackage.set("com.lazynotes.shared")
            xcodeIntegration()
        }
    }

    sourceSets {
        commonMain.get().kotlin.srcDir(generateAccountEnvironment)
        commonMain.dependencies {
            implementation(libs.ktor.core)
            implementation(libs.serialization.json)
            implementation(libs.room3.runtime)
            implementation(libs.sqlite.bundled)
            // Swift Export 通过 KotlinCoroutineSupport 桥接 StateFlow，不导出整个 kotlinx-coroutines-core，
            // 避免 1.11.0 的 Flow.groupByTo 触发 Kotlin 2.5.0 Swift Export 桥接类型错误。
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
