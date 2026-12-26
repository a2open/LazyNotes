# Gradle 工程结构与鸿蒙接入流程

**日常开发只需在 DevEco Studio 构建或运行 `entry`。** 构建 Debug HAP 时，Hvigor 自动向 Gradle 传入 `-Pohos=true`。这个参数只影响本次共享库构建，无需写进 `gradle.properties`，切回 Android 或 iOS 也无需改配置。

## 1. 三端怎样使用共享模块

仓库根目录没有统一的 Gradle 工程。`androidApp/` 和 `shared/` 各有自己的 Wrapper 和 `settings.gradle.kts`。路径 `shared/shared/` 中，第一层是共享工程根目录，第二层是库模块 `:shared`。三端共用的源码在 [shared/shared/src/commonMain](../../shared/shared/src/commonMain)。

```mermaid
flowchart TD
    S["shared/settings.gradle.kts<br/>同一个 :shared 模块"] -->|默认| K["build.gradle.kts<br/>标准 Kotlin Multiplatform"]
    S -->|"-Pohos=true"| O["build.ohos.gradle.kts<br/>CPF Kotlin + AKInterop"]
    K --> A["commonMain<br/>+ androidMain"]
    K --> I["commonMain<br/>+ iosMain"]
    O --> H["commonMain<br/>+ ohosMain"]
    A -->|"源码联调或 Maven AAR"| Android["androidApp/ · Gradle"]
    I -->|"LazyNotesShared.framework"| Apple["iosApp/ · Xcode"]
    H -->|"libkn.so 和类型声明"| Harmony["harmonyApp/ · Hvigor"]
```

- **Android** 在 [应用模块](../../androidApp/app/build.gradle.kts) 中声明 `implementation(sdk.shared)`。[仓库默认值](../../androidApp/gradle.properties)为 `useSharedSource=true`，[应用设置](../../androidApp/settings.gradle.kts)通过 `includeBuild("../shared")` 将依赖替换为源码模块。传 `-PuseSharedSource=false` 则使用已发布到本地 Maven 仓库的 AAR。
- **iOS** 由 Xcode 在编译 Swift 前运行 [build-shared.sh](../../iosApp/build-shared.sh)，调用 `:shared:embedAndSignAppleFrameworkForXcode`，为当前设备或模拟器生成框架。
- **鸿蒙** 由 [entry 的 Hvigor 插件](../../harmonyApp/entry/hvigorfile.ts)注册同步任务。它调用 Gradle 生成动态库和类型声明，Hvigor 再编译 ArkTS 并打包。

### 为什么有两套 build 脚本

当前 iOS 使用的 SKIE 与鸿蒙所需的 CPF Kotlin 版本不兼容，标准 Kotlin 插件也不提供 `ohosArm64()`。因此 [shared/settings.gradle.kts](../../shared/settings.gradle.kts) 在解析项目插件前就选择工具链。下面摘录了决定脚本文件名的代码。

```kotlin
val buildOhos = providers.gradleProperty("ohos").orNull == "true"

// 省略仓库和版本目录配置
include(":shared")
if (buildOhos) {
    rootProject.buildFileName = "build.ohos.gradle.kts"
    project(":shared").buildFileName = "build.ohos.gradle.kts"
}
```

| 配置位置 | 默认构建 | 加上 `-Pohos=true` |
| --- | --- | --- |
| 工程根脚本，声明插件 | [shared/build.gradle.kts](../../shared/build.gradle.kts) | [shared/build.ohos.gradle.kts](../../shared/build.ohos.gradle.kts) |
| 模块脚本，配置目标、依赖和任务 | [shared/shared/build.gradle.kts](../../shared/shared/build.gradle.kts) | [shared/shared/build.ohos.gradle.kts](../../shared/shared/build.ohos.gradle.kts) |
| 共享工程的版本目录 | [kmp.versions.toml](../../shared/gradle/kmp.versions.toml) 和 [sdk.versions.toml](../../gradle/sdk.versions.toml) | 仅 [ohos.versions.toml](../../shared/gradle/ohos.versions.toml) |

每次构建只加载一套脚本。Android 应用另有自己的 [libs.versions.toml](../../androidApp/gradle/libs.versions.toml)。`-PuseSharedSource` 控制 Android 从哪里获取共享库，`-Pohos` 控制共享工程用哪套工具链，两者作用不同。详见[独立构建决策](../adr/0006-independent-builds.md)。

## 2. 从 Kotlin 源码到鸿蒙安装包

首次检出时按[鸿蒙工程说明](../../harmonyApp/README.md#构建)安装依赖。构建时，`default@CompileArkTS` 和 `default@ProcessLibs` 都依赖同一个 `:entry:syncOhosDebug`，即使并行构建也只同步一次。同步失败会中止打包，避免把旧库和新页面打进同一个 HAP。

```mermaid
flowchart TD
    Start["DevEco 运行 entry 或<br/>命令行构建 Debug HAP"] --> V["Hvigor 前置任务<br/>:entry:syncOhosDebug"]
    V -->|"-Pohos=true"| K["Gradle · :shared:syncOhosDebug"]
    K --> L["CPF Kotlin/Native<br/>链接 Arm64 和 x64"]
    K --> D["AKInterop<br/>为导出函数生成类型声明"]
    L -->|"两份 libkn.so"| T["核对表结构和接口声明<br/>复制到 harmonyApp/entry/"]
    D -->|"ffi_export.d.ts"| T
    SDK["DevEco SDK"] -->|"libc++_shared.so"| T
    T -->|"动态库"| B["Hvigor · ProcessLibs"]
    T -->|"类型声明"| F["Hvigor · CompileArkTS"]
    F -->|"ArkTS 字节码"| P["Hvigor · PackageHap"]
    B -->|"两种架构的动态库"| P
```

[同步脚本](../../harmonyApp/hvigor/syncOhosDebug.ts)在相邻的 `shared/` 目录启动 Wrapper，把 Hvigor 选用的 SDK 路径传给 Gradle 子进程。Gradle 负责判断哪些 Kotlin 源码需要重编。没有改动时，日志中的 `:shared:syncOhosDebug UP-TO-DATE` 表示产物仍可复用。

[鸿蒙模块脚本](../../shared/shared/build.ohos.gradle.kts)声明了两个编译目标。`baseName = "kn"` 决定了 ArkTS 导入的库名是 `libkn.so`。

```kotlin
listOf(ohosArm64(), ohosX64()).forEach { target ->
    target.binaries.sharedLib { baseName = "kn" }
}
```

同步任务依赖 `linkDebugSharedOhosArm64`、`linkDebugSharedOhosX64` 和 `copyFfiDts`。生成物先写入 `shared/shared/build/ohos/`。两个架构的 Room 表结构都要与 [v1 基线](../../shared/shared/schemas/com.lazynotes.shared.notes.NotesDatabase/1.json)一致，导出声明也要一致，任务才会复制文件。

| 相对 `harmonyApp/entry/` 的位置 | 文件 | 用途 |
| --- | --- | --- |
| `libs/arm64-v8a/`、`libs/x86_64/` | 每个目录都有 `libkn.so` 和 `libc++_shared.so` | 设备加载对应架构的 Kotlin 实现和 C++ 运行库 |
| `src/main/cpp/types/libkn/` | `ffi_export.d.ts` | ArkTS 编译器据此检查函数签名，文件本身不包含业务实现 |

动态库和声明由任务生成，已在 [.gitignore](../../.gitignore) 中排除，无需手改或提交。默认未签名包为 `harmonyApp/entry/build/default/outputs/default/entry-default-unsigned.hap`。

**什么时候手动传参数？** 只有直接从 `shared/` 调用鸿蒙 Gradle 任务时才需要，例如单独排查共享库或链接原生测试程序。设置好 `DEVECO_SDK_HOME` 后，可在该目录用 PowerShell 单独复现同步步骤。

```powershell
.\gradlew.bat -Pohos=true :shared:syncOhosDebug
```

## 3. 点击保存后，ArkTS 怎样调用 Kotlin

[Index.ets](../../harmonyApp/entry/src/main/ets/pages/Index.ets) 通过 `import kn from 'libkn.so'` 导入模块，把 `kn` 和应用持久目录 `filesDir` 交给 [GuestNotesModel](../../harmonyApp/entry/src/main/ets/pages/GuestNotesModel.ts)。因此下面的 `bridge` 就是页面导入的 `kn`。

- **编译时**，[entry/oh-package.json5](../../harmonyApp/entry/oh-package.json5) 将 `libkn.so` 映射到本地类型包，[包内配置](../../harmonyApp/entry/src/main/cpp/types/libkn/oh-package.json5)再指向 `ffi_export.d.ts`。
- **加载时**，AKInterop 根据 `ffi` 中的 `registerOnLoad=true` 和 `moduleName="entry"` 自动注册 [OhosGuestBridge.kt](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/OhosGuestBridge.kt) 中带 `@KNExportFunction` 的函数。Kotlin 的 `suspend` 函数在 ArkTS 中返回 `Promise`。

下面是输入有效且读写成功时的调用顺序。

```mermaid
sequenceDiagram
    participant UI as ArkUI 页面
    participant M as GuestNotesModel
    participant K as ohosMain 导出函数
    participant R as 共享仓储与 Room
    UI->>M: 点击保存，调用 save()
    M->>K: bridge.saveGuestNote(filesDir, input)
    K->>K: parseNewNote 校验正文并提取标签
    K->>R: 在游客空间调用 insert()
    R-->>K: 写事务提交
    K-->>M: 返回新笔记 ID
    M->>K: bridge.readGuestNotes(filesDir)
    K->>R: observeTimeline().first()
    R-->>K: 当前游客笔记快照
    K-->>M: 包含 id 和 body 的 JSON 数组字符串
    M-->>UI: 更新列表
```

[OhosNotes.kt](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/notes/OhosNotes.kt) 用宿主传入的目录打开 `filesDir/lazynotes.db`。正文与标签由 [TagParser.kt](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/tags/TagParser.kt) 解析，写事务由 [RoomNoteRepository](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt) 执行。三端复用这些规则，各自的数据库文件保存在本机。

**调试时先看写入结果。** 输入无效会返回空串，写失败会保留草稿。若已返回笔记 ID，随后刷新失败，只重试读取，避免重复插入。完整接口见 [shared/API.md](../../shared/API.md)。

## 4. 修改后怎样验证

| 改动或现象 | 下一步 |
| --- | --- |
| 只改 ArkUI 页面或 ArkTS 状态逻辑 | 直接重建鸿蒙应用。页面模型测试见[测试说明](../../harmonyApp/README.md#测试) |
| 改了共享规则、鸿蒙入口或导出签名 | 重新构建 Debug HAP，检查 `:entry:syncOhosDebug` 日志。导出签名有变化时核对生成的声明、`GuestBridge` 和调用点 |
| Gradle 找不到 `syncOhosDebug` | 确认使用 `shared/` 下的 Wrapper，并传入 `-Pohos=true` |
| ArkTS 找不到模块或函数 | 检查生成的 `ffi_export.d.ts` 和两份 `oh-package.json5`，再核对导出注解 |
| HAP 已生成，想确认实际运行效果 | 检查包内是否包含设备架构对应的两份动态库。签名安装后用 `previewTitle()` 验证跨语言调用，再断网保存两条笔记，结束进程并重启核对 ID、正文和顺序 |

v0.4 的鸿蒙页面只验证本地游客笔记。未签名 HAP 能证明打包完成，设备加载、持久化和异常恢复的结果以[验收清单](../specs/v0.4/tasks.md)为准。工具链选择与早期试验见[鸿蒙接入评估](v0.4.md)。
