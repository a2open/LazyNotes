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
    K --> D["AKInterop<br/>为导出函数和类生成类型声明"]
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

AKInterop 1.3.0 使用 `compact` 模式导出 `commonMain` 的数据类和枚举。标准构建通过 [KMP 版本目录](../../shared/gradle/kmp.versions.toml) 引入同版本的官方 `akinterop-annotation`，不加载 AKInterop 插件或运行时。`commonMain` 使用 `implementation`，Android 应用在源码联调和消费已发布 SDK 时都会解析该注解库。升级时同步更新两个版本目录。

每个架构先单独运行 Room 的 KSP 任务，主编译再处理 AKInterop 并编译两者生成的源码。这样可以避免 Room 触发新一轮符号处理，导致 AKInterop 在生成元数据时访问失效的类型信息。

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

## 3. 游客时间线如何调用 Kotlin

[页面入口](../../harmonyApp/entry/src/main/ets/pages/Index.ets)导入 `libkn.so` 并持有唯一的 [TimelineViewModel](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ts)。首次显示用应用的 `filesDir` 打开会话，隐藏时暂停订阅，返回前台时复用会话并接收最新状态，销毁时关闭会话。`Index` 将展示所需的字段和 `TimelineActions` 直接传给 [TimelineScreen](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineScreen.ets)。预览只传入虚构数据。

- **编译时**，[entry/oh-package.json5](../../harmonyApp/entry/oh-package.json5) 将 `libkn.so` 映射到本地类型包，[包内配置](../../harmonyApp/entry/src/main/cpp/types/libkn/oh-package.json5)再指向 `ffi_export.d.ts`。
- **加载时**，AKInterop 根据 `ffi` 中的 `registerOnLoad=true` 和 `moduleName="entry"` 自动注册时间线会话、`timelineInputFeedback` 和类型化模型。输入反馈复用[三端共享的计算逻辑](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineFeedback.kt)。

鸿蒙共享层用 [`StateFlow<T>.observe(scope, receive)`](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/platform/FlowSubscription.kt) 将当前值和后续状态交给主线程回调。每次调用都在传入的作用域中启动独立的收集任务，返回 `FlowSubscription`。同一条流可同时订阅多次。`cancel()` 只取消对应的任务，可重复调用。

[OhosTimelineSession](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt) 创建 `TimelineStore` 时传入草稿回调，用 `store.state.observe(scope, observer::onStateChanged)` 订阅状态。会话关闭时取消父作用域，结束所有剩余订阅。

页面模型在创建会话时传入 `TimelineDraftCallback`，显示时保存 `session.observe(observer)` 返回的句柄，隐藏时调用 `cancel()` 暂停订阅但保留会话和草稿。页面恢复时先调用 `refreshTime()` 按[本地日历](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/platform/OhosCalendar.kt)刷新时间标签，再重新订阅。

- `observer.onStateChanged(state)` 直接推送页面状态。[鸿蒙页面模型](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ts)与 [iOS 页面模型](../../iosApp/LazyNotes/Features/Timeline/TimelineViewModel.swift)共用 `TimelineState.sharesRowsWith`。ArkTS 仅在首次收到状态或列表引用变化时读取整组 `NoteRow`，空数组清空列表，页面关闭时释放快照引用。
- `replaceDraft.onReplaceDraft(text)` 独立替换输入并在非空白回填时置位 `editFocusRequested`；输入栏在进入编辑且未锁定时消费聚焦并调用 `acknowledgeEditFocus()` 清除，重选同一条笔记无新状态时也能再次聚焦。编辑模式切换时，模型按新模式刷新输入校验反馈。隐藏期间编辑保存或删除成功会立即清空草稿，恢复后同步刷新反馈。

[TimelineBridge](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineBridge.ts) 将原生行、页面属性和输入反馈转为本地值，每个原生属性只读一次。仅列表变化时复用 `state`，仅页面字段变化时复用 `rows`。

新建笔记时同步清空输入，稍后的保存结果只更新气泡。

```mermaid
sequenceDiagram
    participant UI as ArkUI 时间线
    participant M as TimelineViewModel
    participant K as OhosTimelineSession
    participant S as TimelineStore
    participant R as 共享仓储与 Room
    UI->>M: updateDraft(text)
    M->>K: timelineInputFeedback(text, false)
    K-->>M: 校验结果、计数和提示
    UI->>M: onSubmitNote → submitNote()
    M->>K: session.submit(text)
    K->>S: submit(text)
    S->>S: 校验、解析标签
    S-->>K: replaceDraft("")
    K-->>M: replaceDraft.onReplaceDraft("")
    S-->>K: 发布待保存笔记
    K-->>M: observer.onStateChanged(state)
    M-->>UI: 清空输入并显示新气泡
    S-)R: 发起异步写入
    R-->>S: 写入结果
    S-->>K: 发布最新状态
    K-->>M: observer.onStateChanged(state)
    M-->>UI: 更新气泡，保留下一条草稿
```

导出入口创建会话时固定 `NoteSpace.Guest`，ArkTS 提供应用持久目录和草稿回调。[OhosNotes.kt](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/notes/OhosNotes.kt) 在 `Dispatchers.IO` 上通过 [ProcessNotes](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/notes/NotesDatabase.kt) 打开或复用 `filesDir/lazynotes.db`，按指定空间创建仓储。正文与标签由 [TagParser.kt](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/tags/TagParser.kt) 解析，写事务由 [RoomNoteRepository](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt) 执行。

**调试时区分读取与写入。** 首次读取失败显示重试页，已有内容时保留列表并显示横幅。新建失败的气泡通过 `retrySave(id)` 单独重试，仓储读取失败通过 `retryRead()` 恢复。桥接失败时保留原列表和草稿，重试只重新订阅，等待首帧推送完整列表，不重放写入。完整接口见 [shared/API.md](../../shared/API.md)。

## 4. 修改后怎样验证

| 改动或现象 | 下一步 |
| --- | --- |
| 只改 ArkUI 页面或 ArkTS 状态逻辑 | 直接重建鸿蒙应用。页面模型测试见[测试说明](../../harmonyApp/README.md#测试) |
| 改了共享规则、鸿蒙入口或导出签名 | 重新构建 Debug HAP，检查 `:entry:syncOhosDebug` 日志。导出签名有变化时核对生成的声明、[TimelineBridge](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineBridge.ts) 和调用点 |
| Gradle 找不到 `syncOhosDebug` | 确认使用 `shared/` 下的 Wrapper，并传入 `-Pohos=true` |
| ArkTS 找不到模块或函数 | 检查生成的 `ffi_export.d.ts` 和两份 `oh-package.json5`，再核对导出注解 |
| HAP 已生成，想确认实际运行效果 | 检查包内是否包含设备架构对应的两份动态库。在独立调试包中断网发送两条虚构笔记，编辑其中一条，结束进程并重启核对正文、标签和顺序 |

设备加载、持久化和异常恢复见 [v0.5 任务清单](../specs/v0.5/tasks.md)。v0.4 技术验证页及其专用接口已移除，历史记录见[验收清单](../specs/v0.4/tasks.md)和[鸿蒙接入评估](v0.4.md)。
