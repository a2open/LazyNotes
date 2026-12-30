import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
    alias(libs.plugins.skie)
}

// Android 组合构建按组名和模块名匹配 com.lazynotes:shared。
group = "com.lazynotes"

val generateAccountEnvironment = registerAccountEnvironmentTask()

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
        // KMP 模拟器测试独立运行，没有宿主 App 提供的钥匙串权限。
        // 将测试专用权限嵌入可执行文件，使 IosSessionVaultTest 能读写 Keychain。
        binaries.withType<TestExecutable>().configureEach {
            val entitlements = project.file("src/iosTest/Test.entitlements")
            linkerOpts("-sectcreate", "__TEXT", "__entitlements", entitlements.absolutePath)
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
        // 生成任务从仓库根目录的 .cloudbase/project.json 读取 envId，写入 AccountEnvironment.kt。
        // 把任务传给 srcDir，Gradle 会将其输出目录加入 commonMain，并在编译前按需生成文件。
        commonMain.get().kotlin.srcDir(generateAccountEnvironment)
        commonMain.dependencies {
            implementation(libs.akinterop.annotation)
            implementation(libs.ktor.core)
            implementation(libs.serialization.json)
            implementation(libs.room3.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.coroutines.core)
        }
        androidMain.dependencies { implementation(libs.ktor.okhttp) }
        iosMain.dependencies { implementation(libs.ktor.darwin) }

        commonTest.dependencies {
            implementation(libs.ktor.mock)
            implementation(libs.coroutines.test)
            implementation(kotlin("test"))
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.android.test.runner)
            implementation(kotlin("test-junit"))
        }
    }
}

// Room 为每个编译目标生成数据库实现，共用同一份结构基线。
dependencies {
    add("kspAndroid", libs.room3.compiler)
    add("kspIosArm64", libs.room3.compiler)
    add("kspIosSimulatorArm64", libs.room3.compiler)
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

// 钥匙串测试在默认独立模式下可能报 -25291。先启动 iPhone 模拟器，
// 再给 iosSimulatorArm64Test 传入 -PiosTestDevice=<模拟器 UDID>。不传时沿用默认模式。
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    providers.gradleProperty("iosTestDevice").orNull?.let { udid ->
        device.set(udid)
        // 让 simctl 在这台已启动的模拟器中运行测试，使用它的钥匙串服务。
        standalone.set(false)
    }
}

/** 注册 CloudBase 开发环境常量的源码生成任务。 */
fun registerAccountEnvironmentTask(): TaskProvider<Task> {
    // 只把国内站的有效 envId 写入 Kotlin 常量，不打包原始配置。
    // 缺少配置、ID 无效或仍是示例值时，生成空字符串，让未配置 CloudBase 的开发者也能编译。
    val localBinding =
        providers.fileContents(rootProject.layout.projectDirectory.file("../.cloudbase/project.json"))
    val developmentId = localBinding.asText.orElse("").map { text ->
        val config = runCatching { JsonSlurper().parseText(text) as? Map<*, *> }.getOrNull()
        val id = config?.get("envId") as? String
        id?.takeIf {
            config["site"] == "domestic" && it != "your-env-id" && it.matches(Regex("[a-z0-9][a-z0-9-]{0,62}"))
        }.orEmpty()
    }
    return tasks.register("generateAccountEnvironment") {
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
}
