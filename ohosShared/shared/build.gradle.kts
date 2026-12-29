import com.google.devtools.ksp.gradle.KspAATask
import com.google.devtools.ksp.gradle.KspGradleSubplugin

plugins {
    alias(libs.plugins.ohos.multiplatform)
    alias(libs.plugins.ohos.serialization)
    alias(libs.plugins.ohos.interop)
}

// 两个入口共享模块目录，产物分别写入各自工程根目录下。
layout.buildDirectory.set(rootProject.layout.projectDirectory.dir("shared/build/ohos"))

kotlin {
    listOf(ohosArm64(), ohosX64()).forEach { target ->
        target.binaries.sharedLib { baseName = "kn" }

        // Room 会触发新一轮 KSP，使 AKInterop 1.3.0 compact 在 finish 时读取的符号失效。
        // room 只运行 KSP。生成的 actual 实现交给 main 编译，避免重复编译 commonMain。
        val main = target.compilations.getByName("main")
        val room = target.compilations.create("room")
        room.compileDependencyFiles = main.compileDependencyFiles
        room.compileTaskProvider.configure { enabled = false }
        val roomTask = room.compileKotlinTaskName.replaceFirst("compile", "ksp")
        val roomSources = KspGradleSubplugin.getKspKotlinOutputDir(project, room.defaultSourceSet.name, target.name)
        main.defaultSourceSet.kotlin.srcDir(files(roomSources).builtBy(roomTask))
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.ohos.room)
            implementation(libs.ohos.sqlite)
            implementation(libs.ohos.coroutines)
            implementation(libs.ohos.json)
            implementation(libs.ohos.ktor)
        }
        // 复用仓储契约、时间线替身和输入反馈用例，避免引入其他平台的测试依赖。
        commonTest {
            kotlin.include("**/NoteRepositoryContract.kt")
            kotlin.include("**/timeline/FakeNotes.kt")
            kotlin.include("**/timeline/ComposerFeedbackTest.kt")
            dependencies { implementation(kotlin("test")) }
        }
    }
}

dependencies {
    add("kspOhosArm64Room", libs.room3.compiler)
    add("kspOhosX64Room", libs.room3.compiler)
}

// 两个 KSP 任务可能并行，分别输出到临时目录，禁止覆盖已签入的 Room 基线。
tasks.withType<KspAATask>().matching { it.name.startsWith("kspRoomKotlin") }.configureEach {
    // 仅向 Room 处理器传入共享源码，避免 IDE 将 commonMain 归入两个 Room 模块。
    kspConfig.sourceRoots.from(kotlin.sourceSets.commonMain.get().kotlin)
    val schema = layout.buildDirectory.dir("schemas/$name")
    kspConfig.processorOptions.put("room.schemaLocation", schema.map { it.asFile.absolutePath })
    outputs.dir(schema)
}

ffi {
    generationMode.set("compact")
    registerOnLoad.set(true)
    moduleName.set("entry")
    dtsOutput.set(layout.buildDirectory.file("bridge/ffi_export.d.ts").get().asFile)
}

// 只同步鸿蒙应用需要的文件，不清空宿主的 libs 或类型声明目录。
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
        comparisons[output.resolve("schemas/kspRoomKotlinOhos$target/$schema")] = baseline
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
