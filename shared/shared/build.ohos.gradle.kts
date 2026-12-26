import com.google.devtools.ksp.gradle.KspAATask

plugins {
    alias(libs.plugins.ohos.multiplatform)
    alias(libs.plugins.ohos.serialization)
    alias(libs.plugins.ohos.interop)
}

layout.buildDirectory.set(layout.projectDirectory.dir("build/ohos"))

kotlin {
    listOf(ohosArm64(), ohosX64()).forEach { target ->
        target.binaries.sharedLib { baseName = "kn" }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.ohos.room)
            implementation(libs.ohos.sqlite)
            implementation(libs.ohos.coroutines)
            implementation(libs.ohos.json)
            implementation(libs.ohos.ktor)
        }
        // 鸿蒙验证工程复用文件仓储契约，暂不引入其他平台的网络和 UI 测试依赖。
        commonTest {
            kotlin.include("**/NoteRepositoryContract.kt")
            dependencies { implementation(kotlin("test")) }
        }
    }
}

dependencies {
    add("kspOhosArm64", libs.room3.compiler)
    add("kspOhosX64", libs.room3.compiler)
}

// 两个 KSP 任务可能并行，分别输出到临时目录，禁止覆盖已签入的 Room 基线。
tasks.withType<KspAATask>().configureEach {
    val schema = layout.buildDirectory.dir("schemas/$name")
    kspConfig.processorOptions.put("room.schemaLocation", schema.map { it.asFile.absolutePath })
    outputs.dir(schema)
}

ffi {
    registerOnLoad.set(true)
    moduleName.set("entry")
    dtsOutput.set(layout.buildDirectory.file("bridge/ffi_export.d.ts").get().asFile)
}

// 只同步验证页需要的文件，不清空宿主的 libs 或类型声明目录。
tasks.register("syncOhosDebug") {
    group = "build"
    description = "检查两种架构的 Room 结构和 ArkTS 接口，向鸿蒙工程交付 Debug 动态库。"
    dependsOn("linkDebugSharedOhosArm64", "linkDebugSharedOhosX64", "copyFfiDts")
    val sdk = providers.environmentVariable("DEVECO_SDK_HOME").orNull
        ?: error("请设置 DEVECO_SDK_HOME 指向 DevEco Studio 的 sdk 目录")
    val runtime = file("$sdk/default/openharmony/native/llvm/lib")
    val output = layout.buildDirectory.get().asFile
    val entry = rootProject.file("../harmonyApp/entry")
    val declaration = output.resolve("bridge/ffi_export.d.ts")
    val typeFile = entry.resolve("src/main/cpp/types/libkn/ffi_export.d.ts")
    val schema = "com.lazynotes.shared.notes.NotesDatabase/1.json"
    val baseline = file("schemas/$schema")
    val abiNames = mapOf("Arm64" to "arm64-v8a", "X64" to "x86_64")
    val files = mutableMapOf(declaration to typeFile)
    val comparisons = mutableMapOf<File, File>()
    for ((target, abi) in abiNames) {
        val arch = if (target == "Arm64") "aarch64" else "x86_64"
        val lib = entry.resolve("libs/$abi")
        files[output.resolve("bin/ohos$target/debugShared/libkn.so")] = lib.resolve("libkn.so")
        files[runtime.resolve("$arch-linux-ohos/libc++_shared.so")] = lib.resolve("libc++_shared.so")
        comparisons[output.resolve("schemas/kspKotlinOhos$target/$schema")] = baseline
        comparisons[output.resolve("generated/ksp/ohos$target/ohos${target}Main/resources/ffi_export.d.ts")] = declaration
    }
    inputs.files(files.keys, comparisons.keys, baseline)
    outputs.files(files.values)
    doLast {
        comparisons.forEach { (generated, expected) ->
            check(generated.readLines() == expected.readLines()) { "$generated 与 $expected 不一致" }
        }
        files.forEach { (source, destination) -> source.copyTo(destination, overwrite = true) }
    }
}
