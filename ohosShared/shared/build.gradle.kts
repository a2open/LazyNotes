import com.google.devtools.ksp.gradle.KspAATask
import com.google.devtools.ksp.gradle.KspGradleSubplugin
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    alias(libs.plugins.ohos.multiplatform)
    alias(libs.plugins.ohos.serialization)
    alias(libs.plugins.ohos.interop)
}

// 鸿蒙与 Android、iOS 共用 shared/shared 模块目录。将鸿蒙产物单独写入 ohosShared，避免 clean 时误删其他平台的产物。
layout.buildDirectory.set(rootProject.layout.projectDirectory.dir("shared/build/ohos"))

apply(from = "account-environment.gradle.kts")

kotlin {
    listOf(ohosArm64(), ohosX64()).forEach { target ->
        // 将 Kotlin 共享代码编译为鸿蒙 ArkTS 加载的动态库 libkn.so。
        target.binaries.sharedLib { baseName = "kn" }
        configureRoomKsp(target)
    }

    sourceSets {
        commonMain.get().kotlin.srcDir(tasks.named("generateAccountEnvironment"))
        commonMain.dependencies {
            implementation(libs.ohos.room)
            implementation(libs.ohos.sqlite)
            implementation(libs.ohos.coroutines)
            implementation(libs.ohos.json)
            implementation(libs.ohos.ktor.curl)
        }

        // 复用仓储契约、合并契约、同步契约、时间线替身和输入反馈用例，避免引入其他平台的测试依赖。
        commonTest {
            kotlin.include("**/NoteRepositoryContract.kt")
            kotlin.include("**/sync/GuestMergeContract.kt")
            kotlin.include("**/sync/SyncPullContract.kt")
            kotlin.include("**/sync/SyncPushContract.kt")
            kotlin.include("**/timeline/FakeNotes.kt")
            kotlin.include("**/timeline/ComposerFeedbackTest.kt")
            dependencies { implementation(kotlin("test")) }
        }
    }
}

// 两种架构共用一份类型声明，同步前会检查它们导出的接口是否一致。
val arkTsDeclaration = layout.buildDirectory.file("bridge/ffi_export.d.ts")

ffi {
    generationMode.set("compact")
    // entry 加载 libkn.so 时自动注册 Kotlin 接口。
    registerOnLoad.set(true)
    moduleName.set("entry")
    dtsOutput.set(arkTsDeclaration.get().asFile)
}

// Hvigor 构建 Debug 应用前调用 syncOhosDebug，校验通过后才会更新 entry。
registerOhosDebugTasks()

// region Room 代码生成
/**
 * 将 Room 和 AKInterop 拆到不同的 KSP 任务中，隔离各自的代码生成过程。
 * 共用任务时，Room 会触发下一轮处理，导致 AKInterop 1.3.0 在 compact 模式下读取上一轮的符号失败。
 *
 * 这里不强制两个 KSP 任务串行执行。main 编译前，Room 必须先生成数据库实现。
 */
fun configureRoomKsp(target: KotlinNativeTarget) {
    val main = target.compilations.getByName("main")
    val room = target.compilations.create("room")
    room.compileDependencyFiles = main.compileDependencyFiles
    // room 只生成代码，由 main 统一编译，避免重复编译共享源码。
    room.compileTaskProvider.configure { enabled = false }

    // builtBy 让 main 编译前自动运行对应架构的 Room 代码生成任务。
    val roomTask = room.compileKotlinTaskName.replaceFirst("compile", "ksp")
    val roomSources = KspGradleSubplugin.getKspKotlinOutputDir(
        project, room.defaultSourceSet.name, target.name
    )
    main.defaultSourceSet.kotlin.srcDir(files(roomSources).builtBy(roomTask))

    // 只让 Room 处理器读取 commonMain，避免 IDE 将共享源码重复归入 room 模块。
    val platform = target.name.replaceFirstChar { it.uppercase() }
    dependencies.add("ksp${platform}Room", libs.room3.compiler)
    tasks.withType<KspAATask>().matching { it.name == roomTask }.configureEach {
        kspConfig.sourceRoots.from(kotlin.sourceSets.commonMain.get().kotlin)

        // 两个架构独立生成数据库结构，供同步前与仓库中的基线比对。
        val schema = layout.buildDirectory.dir("schemas/$name")
        kspConfig.processorOptions.put("room.schemaLocation", schema.map { it.asFile.absolutePath })
        outputs.dir(schema)
    }
}
// endregion

// region 鸿蒙 Debug 产物校验与同步
/**
 * 注册鸿蒙 Debug 构建所需的 Gradle 任务。注册时不会编译或复制文件。
 *
 * Hvigor 打包前调用 syncOhosDebug，构建 Arm64 和 X64 动态库，并检查两个架构的
 * Room 数据库结构是否符合仓库基线、导出的 ArkTS 接口是否与共用的类型声明一致。
 *
 * 全部校验通过后，将以下三类文件复制到鸿蒙应用。
 * - `libkn.so` 由 Kotlin/Native 编译共享源码生成，包含供 ArkTS 调用的业务实现。
 * - `libc++_shared.so` 由鸿蒙 SDK 提供，是加载 `libkn.so` 所需的 C++ 运行库。
 * - `ffi_export.d.ts` 由 AKInterop 根据 Kotlin 导出的接口生成，供 ArkTS 编译器检查类型。
 *
 * 两个动态库按架构分别复制到 `entry/libs` 下的对应目录。
 * 两种架构共用一份类型声明，复制到 `entry/src/main/cpp/types/libkn`。
 */
fun registerOhosDebugTasks() {
    val entry = rootProject.file("../harmonyApp/entry")
    val output = layout.buildDirectory.get().asFile
    val runtimeDir = providers.environmentVariable("DEVECO_SDK_HOME").map {
        File(it, "default/openharmony/native/llvm/lib")
    }
    val declaration = arkTsDeclaration.get().asFile
    val schema = "com.lazynotes.shared.notes.NotesDatabase/1.json"
    val baseline = file("schemas/$schema")

    // 同一架构在 Kotlin、鸿蒙应用和 SDK 中的目录名不同。校验和复制共用以下路径。
    class Artifacts(target: String, val abi: String, sdkArch: String) {
        val linkTask = "linkDebugSharedOhos$target"
        val library = output.resolve("bin/ohos$target/debugShared/libkn.so")
        val runtime = runtimeDir.map { it.resolve("$sdkArch-linux-ohos/libc++_shared.so") }
        val database = output.resolve("schemas/kspRoomKotlinOhos$target/$schema")
        val types =
            output.resolve("generated/ksp/ohos$target/ohos${target}Main/resources/ffi_export.d.ts")
    }

    val targets = listOf(
        Artifacts("Arm64", "arm64-v8a", "aarch64"),
        Artifacts("X64", "x86_64", "x86_64")
    )

    val verify = tasks.register("verifyOhosDebug") {
        group = "verification"
        description = "检查两种架构的动态库、数据库结构和 ArkTS 接口。"
        dependsOn("copyFfiDts", targets.map { it.linkTask })
        check(runtimeDir.isPresent) { "请设置 DEVECO_SDK_HOME 指向 DevEco Studio 的 sdk 目录" }

        // Copy 会跳过缺失的文件，先要求所有输入存在，避免应用继续使用旧库。
        for (target in targets) {
            inputs.file(target.library)
            inputs.file(target.runtime)
            verifySameContent(target.database, baseline)
            verifySameContent(target.types, declaration)
        }
    }

    val libraries = tasks.register<Copy>("copyOhosLibraries") {
        group = "build"
        description = "将两种架构的 libkn.so 和 libc++_shared.so 复制到鸿蒙应用的 entry/libs 目录。"
        dependsOn(verify)
        into(entry.resolve("libs"))
        for (target in targets) {
            into(target.abi) { from(target.library, target.runtime) }
        }
    }

    // 保留类型目录中由鸿蒙工程维护的 oh-package.json5。
    val declarations = tasks.register<Copy>("copyOhosDeclarations") {
        group = "build"
        description = "将 Kotlin 导出的类型声明 ffi_export.d.ts 复制到鸿蒙应用，供 ArkTS 编译使用。"
        dependsOn(verify)
        from(declaration)
        into(entry.resolve("src/main/cpp/types/libkn"))
    }

    tasks.register("syncOhosDebug") {
        group = "build"
        description = "向鸿蒙工程同步 Debug 动态库和 ArkTS 类型声明。"
        dependsOn(libraries, declarations)
    }
}

fun Task.verifySameContent(generated: File, expected: File) {
    inputs.file(generated)
    inputs.file(expected)
    doLast {
        check(generated.readLines() == expected.readLines()) { "$generated 与 $expected 不一致" }
    }
}
// endregion
