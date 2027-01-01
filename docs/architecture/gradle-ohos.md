# Gradle 工程结构与鸿蒙接入流程

**日常开发只需在 DevEco Studio 构建或运行 `entry`。** Hvigor 自动调用 [ohosShared](../../ohosShared/README.md) 的 Gradle Wrapper。

## 1. 三端怎样使用共享模块

仓库根目录没有统一的 Gradle 工程。`androidApp/`、`ohosShared/` 和 `shared/` 各有自己的 Wrapper 和 `settings.gradle.kts`。路径 `shared/shared/` 中，第一层是共享工程根目录，第二层是库模块 `:shared`。三端共用的源码在 [shared/shared/src/commonMain](../../shared/shared/src/commonMain)。

```mermaid
flowchart TD
    S["shared/settings.gradle.kts"] --> K["标准 Kotlin Multiplatform"]
    T["ohosShared/settings.gradle.kts"] --> O["CPF Kotlin + AKInterop"]
    K --> A["commonMain<br/>+ androidMain"]
    K --> I["commonMain<br/>+ iosMain"]
    O --> H["commonMain<br/>+ ohosMain"]
    A -->|"源码联调"| Android["androidApp/ · Gradle"]
    I -->|"LazyNotesShared.framework"| Apple["iosApp/ · Xcode"]
    H -->|"libkn.so 和类型声明"| Harmony["harmonyApp/ · Hvigor"]
```

- **Android** 在 [应用模块](../../androidApp/app/build.gradle.kts) 中声明 `implementation("com.lazynotes:shared")`，由 [组合构建](../../androidApp/settings.gradle.kts) 自动解析为相邻的共享源码模块。
- **iOS** 由 Xcode 在编译 Swift 前运行 [build-shared.sh](../../iosApp/build-shared.sh)，调用 `:shared:embedAndSignAppleFrameworkForXcode`，为当前设备或模拟器生成框架。
- **鸿蒙** 由 [entry 的 Hvigor 插件](../../harmonyApp/entry/hvigorfile.ts)注册同步任务。它调用 Gradle 生成动态库和类型声明，Hvigor 再编译 ArkTS 并打包。

### 为什么分开构建

SKIE 0.10.17 不接受 CPF Kotlin 的版本后缀，标准 Kotlin 插件也不提供鸿蒙目标。两个 Gradle 工程各自解析插件和依赖，在 Android Studio 中分窗口打开。

| 配置 | Android 与 iOS | 鸿蒙 |
| --- | --- | --- |
| 工程入口 | [shared](../../shared/settings.gradle.kts) | [ohosShared](../../ohosShared/settings.gradle.kts) |
| 模块脚本 | [标准 KMP](../../shared/shared/build.gradle.kts) | [CPF](../../ohosShared/shared/build.gradle.kts) |
| 版本目录 | [标准依赖](../../shared/gradle/libs.versions.toml) | [鸿蒙依赖](../../ohosShared/gradle/libs.versions.toml) |

两个工程的 `:shared` 都指向 `shared/shared/`。鸿蒙工程固定指定自己的模块脚本，Android Studio 因而能在真实模块目录下展示源码树。鸿蒙生成文件写到独立工程的构建目录。详见[独立构建决策](../adr/0006-independent-builds.md)。

两个模块脚本共用 [account-environment.gradle.kts](../../shared/shared/account-environment.gradle.kts)。任务 `generateAccountEnvironment` 从仓库根目录的 `.cloudbase/project.json` 读取国内站环境 ID，在各自的构建目录生成 `AccountEnvironment.kt`。缺失、无效或示例配置生成空值，游客功能仍可使用。原始配置文件不会打包。

## 2. 从 Kotlin 源码到鸿蒙安装包

首次检出时按[鸿蒙工程说明](../../harmonyApp/README.md#构建)安装依赖。构建时，`default@CompileArkTS` 和 `default@ProcessLibs` 都依赖同一个 `:entry:syncOhosDebug`，即使并行构建也只同步一次。同步失败会中止打包，避免把旧库和新页面打进同一个 HAP。

```mermaid
flowchart TD
    Start["DevEco 运行 entry 或<br/>命令行构建 Debug HAP"] --> V["Hvigor 前置任务<br/>:entry:syncOhosDebug"]
    V -->|ohosShared/gradlew| K["Gradle · :shared:syncOhosDebug"]
    K --> L["CPF Kotlin/Native<br/>链接 Arm64 和 x64"]
    K --> D["AKInterop<br/>为导出函数和类生成类型声明"]
    L -->|"两份 libkn.so"| T["核对表结构和接口声明<br/>复制到 harmonyApp/entry/"]
    D -->|"ffi_export.d.ts"| T
    SDK["DevEco SDK"] -->|"libc++_shared.so"| T
    T -->|"ffi_export.d.ts"| G["Hvigor · 自动识别共享枚举<br/>内容变化时写入 SharedEnums.ts"]
    G -->|"同步完成"| B["Hvigor · ProcessLibs"]
    G -->|"共享声明和字符串枚举"| F["Hvigor · CompileArkTS"]
    F -->|"ArkTS 字节码"| P["Hvigor · PackageHap"]
    B -->|"两种架构的动态库"| P
```

[同步脚本](../../harmonyApp/hvigor/syncOhosDebug.ts)在相邻的 `ohosShared/` 目录启动 Wrapper，把 Hvigor 选用的 SDK 路径传给 Gradle 子进程。Gradle 负责判断哪些 Kotlin 源码需要重编。没有改动时，日志中的 `:shared:syncOhosDebug UP-TO-DATE` 表示产物仍可复用。

[鸿蒙模块脚本](../../ohosShared/shared/build.gradle.kts)声明了两个编译目标。`baseName = "kn"` 决定了 ArkTS 导入的库名是 `libkn.so`。

```kotlin
listOf(ohosArm64(), ohosX64()).forEach { target ->
    target.binaries.sharedLib { baseName = "kn" }
}
```

AKInterop 1.3.0 使用 `compact` 模式导出 `commonMain` 的数据类和枚举。标准构建通过 [KMP 版本目录](../../shared/gradle/libs.versions.toml) 引入同版本的官方 `akinterop-annotation`，不加载 AKInterop 插件或运行时。`commonMain` 使用 `implementation`，Android 应用通过共享源码解析该注解库。升级时同步更新两个版本目录。

每个架构先单独运行 Room 的 KSP 任务，主编译再处理 AKInterop 并编译两者生成的源码。这样可以避免 Room 触发新一轮符号处理，导致 AKInterop 在生成元数据时访问失效的类型信息。

同步任务依赖 `linkDebugSharedOhosArm64`、`linkDebugSharedOhosX64` 和 `copyFfiDts`。生成物先写入 `ohosShared/shared/build/ohos/`。两个架构的 Room 表结构都要与 [v1 基线](../../shared/shared/schemas/com.lazynotes.shared.notes.NotesDatabase/1.json)一致，导出声明也要一致，任务才会复制文件。

| 相对 `harmonyApp/entry/` 的位置 | 文件 | 用途 |
| --- | --- | --- |
| `libs/arm64-v8a/`、`libs/x86_64/` | 每个目录都有 `libkn.so` 和 `libc++_shared.so` | 设备加载对应架构的 Kotlin 实现和 C++ 运行库 |
| `src/main/cpp/types/libkn/` | `ffi_export.d.ts` | ArkTS 编译器据此检查函数签名，文件本身不包含业务实现 |

动态库和声明由任务生成，已在 [.gitignore](../../.gitignore) 中排除，无需手改或提交。默认未签名包为 `harmonyApp/entry/build/default/outputs/default/entry-default-unsigned.hap`。

单独排查共享库时，设置 `DEVECO_SDK_HOME` 后在 `ohosShared/` 运行以下命令。

```powershell
.\gradlew.bat :shared:syncOhosDebug
```

### 共享枚举如何生成

**修改 Kotlin 枚举后，重新构建 Debug HAP。** 单独运行上面的 Gradle 命令只同步动态库和声明。生成 [SharedEnums.ts](../../harmonyApp/entry/src/main/ets/core/generated/SharedEnums.ts) 的步骤由 [Hvigor 前置任务](../../harmonyApp/entry/hvigorfile.ts)在 Gradle 成功返回后执行。

1. AKInterop 将 Kotlin 枚举导出为类。例如，`SaveStatus.Failed` 在 `ffi_export.d.ts` 中对应 `static get Failed(): SaveStatus`，实例的 `name` 类型为 `string`。
2. [生成脚本](../../harmonyApp/hvigor/generateSharedEnums.ts)扫描所有导出类，查找同时具有 `readonly name: string`、`readonly ordinal: number`、接收同类型参数并返回数字的 `compareTo` 及返回自身类型的静态 getter 的类。新增导出枚举无需登记。
3. 脚本按 getter 声明顺序生成字符串枚举，例如 `Failed = 'Failed'`。同时为每个枚举生成转换函数，例如 `parseSaveStatus(note.saveStatus)`。函数通过 `import type` 引用原生枚举类型，内部读取并校验 `value.name`。非空参数返回对应的枚举值，未知名称会抛出包含枚举类型和原始名称的异常。`null` 和 `undefined` 统一返回 `null`。调用方按需指定默认值，例如 `parseViewState(this.state?.viewState) ?? ViewState.Loading`。
4. 每次都从当前声明生成完整内容，因此删除或改名的类型和成员不会残留。同步后仍需检查业务代码对新状态的处理。

**增量构建。** 即使 Gradle 显示 `UP-TO-DATE`，Hvigor 前置任务仍会读取声明并比较生成结果。只有文件缺失或内容变化时才写入。内容相同会保留时间戳，其他编译输入也未变化时，`default@CompileArkTS` 可以跳过。

**版本管理。** 将 `SharedEnums.ts` 的变化与 Kotlin 改动一起提交，供首次构建前的预览和 Node 测试直接导入，避免加载原生库。请勿手改生成文件。

## 3. 游客时间线如何调用 Kotlin

[EntryAbility](../../harmonyApp/entry/src/main/ets/entryability/EntryAbility.ets) 在 `onCreate` 中调用 `kn.initialize(this.context.filesDir, this.context.cacheDir)`。[OhosEnvironment](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/platform/OhosEnvironment.kt) 一次绑定持久目录和缓存目录，只保存路径。同一进程重复初始化时，两条路径都必须一致。数据库使用 `filesDir`，待上传的头像缩略图使用 `cacheDir/avatars`。

[页面入口](../../harmonyApp/entry/src/main/ets/pages/Index.ets)挂载 [AppNavigation](../../harmonyApp/entry/src/main/ets/navigation/AppNavigation.ets)，由 [AppNavigator](../../harmonyApp/entry/src/main/ets/navigation/AppNavigator.ets) 管理导航栈。[TimelineRoute](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineRoute.ets) 持有唯一的 [TimelineViewModel](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets)。页面模型直接导入 `libkn.so`，首次显示时打开会话，隐藏时暂停订阅，返回前台时复用会话并接收最新状态，销毁时关闭会话。`TimelineRoute` 将展示所需的字段和 `TimelineActions` 直接传给 [TimelineScreen](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineScreen.ets)。预览只传入虚构数据。

- **编译时**，[entry/oh-package.json5](../../harmonyApp/entry/oh-package.json5) 将 `libkn.so` 映射到本地类型包，[包内配置](../../harmonyApp/entry/src/main/cpp/types/libkn/oh-package.json5)再指向 `ffi_export.d.ts`。
- **加载时**，AKInterop 根据 `ffi` 中的 `registerOnLoad=true` 和 `moduleName="entry"` 自动注册 `initialize`、账号导航、认证、时间线、个人主页、标签和检索会话、`composerFeedback` 和类型化模型。输入反馈复用[三端共享的计算逻辑](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineFeedback.kt)。

鸿蒙共享层用 [`StateFlow<T>.observe(scope, receive)`](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/platform/FlowSubscription.kt) 将当前值和后续状态交给主线程回调。每次调用都在传入的作用域中启动独立的收集任务，返回 `FlowSubscription`。同一条流可同时订阅多次。`cancel()` 只取消对应的任务，可重复调用。

[个人主页](../../harmonyApp/entry/src/main/ets/feature/profile/ProfileRoute.ets)和[个人信息页](../../harmonyApp/entry/src/main/ets/feature/profile/ProfileInfoRoute.ets)分别调用 [createProfileStore](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/profile/OhosProfile.kt) 创建独立会话。主页传 `true` 订阅当前空间统计，个人信息页传 `false` 跳过统计。`observeProfile` 每次交付一个 `ProfileState`，两页从 `identity` 读取已保存资料，主页从 `stats` 读取统计，昵称弹窗从 `nicknameDraft` 读取草稿。

[标签管理](../../harmonyApp/entry/src/main/ets/feature/tags/TagManagementRoute.ets)通过 [observeTagManagement](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/tags/OhosTags.kt) 订阅标签列表和弹窗快照。改名输入和读取重试时通过 `sharesTagsWith` 复用数组。各页面共用进程数据库，统计只查询页面创建时确定的空间。目的页隐藏或应用进入后台时暂停订阅，返回时接收最新快照。

[AppDialogHost](../../harmonyApp/entry/src/main/ets/ui/component/AppDialogs.ets) 封装 ArkUI 的 `presentCustomDialog` 与 `DialogController`，弹窗显示期间业务页面保持订阅，内部卡片（如标签管理页的重命名和删除弹窗）直接通过 `@ComponentV2` 响应式刷新输入草稿、错误信息和按钮状态。系统返回与遮罩点击通过 `onWillDismiss` 按 `canDismiss` 动态拦截或转交业务层关闭，写入期间锁定弹窗。

[createTimelineStore](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt) 创建 `TimelineStore` 时传入草稿回调。`observeTimeline` 收集 `TimelineState`，`observeTimelineIdentity` 独立收集账号会话的资料并交付 `ProfileIdentity`。更新标题与气泡头像时无需重新读取 `rows`。两项订阅都在时间线 Store 的作用域内，关闭 Store 时一并结束。

页面模型在创建会话时传入 `replaceDraft: (text: string) => void`，显示时分别保存两个订阅句柄，隐藏时逐一调用 `cancel()` 暂停订阅但保留会话和草稿。页面恢复时先调用 `refreshTime()` 按[本地日历](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/platform/OhosCalendar.kt)刷新时间标签，再重新订阅。

- `observer(state)` 直接推送页面状态。[鸿蒙页面模型](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets)与 [iOS 页面模型](../../iosApp/LazyNotes/Features/Timeline/TimelineViewModel.swift)共用 `TimelineState.sharesRowsWith`。ArkTS 仅在首次收到状态或列表引用变化时读取整组 `NoteRow`，空数组清空列表，页面关闭时释放快照引用。
- `replaceDraft(text)` 独立替换输入并在前台回填非空白编辑正文时递增草稿的 `@Trace focusToken`；输入栏（[TimelineComposer](../../harmonyApp/entry/src/main/ets/feature/timeline/components/TimelineComposer.ets)）通过 `@Monitor('draft.focusToken')` 在下一帧聚焦并将光标移至文末，重选同一条笔记无新状态时也能再次聚焦。编辑模式切换时，模型按新模式刷新输入校验反馈。隐藏期间编辑保存或删除成功会立即清空草稿，恢复后同步刷新反馈。

[SharedEnums](../../harmonyApp/entry/src/main/ets/core/generated/SharedEnums.ts) 中的转换函数校验原生枚举名，遇到未知名称时抛出错误。AKInterop 可能为同一枚举值返回不同的包装对象，因此页面比较 `SaveStatus.Failed` 等字符串枚举值，避免依赖对象引用。

新建笔记时同步清空输入，稍后的保存结果只更新气泡。

```mermaid
sequenceDiagram
    participant UI as ArkUI 时间线
    participant M as TimelineViewModel
    participant K as OhosTimeline.kt
    participant S as TimelineStore
    participant R as 共享仓储与 Room
    UI->>M: updateDraft(text)
    M->>K: composerFeedback(text, false)
    K-->>M: 校验结果、计数和提示
    UI->>M: onSubmitNote → submitNote()
    M->>S: store.submit(text)
    S->>S: 校验、解析标签
    S-->>M: replaceDraft("")
    S-->>K: 发布待保存笔记
    K-->>M: observer(state)
    M-->>UI: 清空输入并显示新气泡
    S-)R: 发起异步写入
    R-->>S: 写入结果
    S-->>K: 发布最新状态
    K-->>M: observer(state)
    M-->>UI: 更新气泡，保留下一条草稿
```

### 认证与数据空间

[OhosAccount.kt](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/account/OhosAccount.kt) 为进程提供一个共享的 `AccountStore`。首次认证请求才创建 Ktor Curl 客户端并读取或生成沙箱中的随机安装标识。Curl 使用系统根证书目录，超时和禁用重定向的配置由三端共用。当前凭据只保留在内存中，冷启动回到游客空间。

`Index` 订阅 `observeSessionNavigation`，在本地身份就绪后按 `sessionKey` 创建导航栈。登录或注册通过访问核验后，旧栈及其订阅、草稿一并释放。续期沿用原栈。页面只向共享层提交业务参数，无需传入用户 ID。

时间线、检索、标签和主页统计在创建时通过 `currentNotesSource()` 固定 `NoteSpace.Guest` 或 `NoteSpace.Account(userId)`。延迟打开仓储或重试读取都沿用该空间。登录不会移动游客笔记。[OhosNotes.kt](../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/notes/OhosNotes.kt) 在 `Dispatchers.IO` 上通过 [ProcessNotes](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/notes/NotesDatabase.kt) 打开或复用 `filesDir/lazynotes.db`，按指定空间创建仓储。正文与标签由 [TagParser.kt](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/tags/TagParser.kt) 解析，写事务由 [RoomNoteRepository](../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt) 执行。

**调试时区分读取与写入。** 首次读取失败显示重试页，已有内容时保留列表并显示横幅。新建失败的气泡通过 `retrySave(id)` 单独重试，仓储读取失败通过 `retryRead()` 恢复。桥接失败时保留原列表和草稿，重试只重新订阅，等待首帧推送完整列表，不重放写入。完整接口见 [shared/API.md](../../shared/API.md)。

## 4. 修改后怎样验证

| 改动或现象 | 下一步 |
| --- | --- |
| 只改 ArkUI 页面或 ArkTS 状态逻辑 | 直接重建鸿蒙应用。页面模型测试见[测试说明](../../harmonyApp/README.md#测试) |
| 改了共享规则、鸿蒙入口或导出签名 | 重新构建 Debug HAP，检查 `:entry:syncOhosDebug` 日志。导出签名有变化时核对生成的声明和 [TimelineViewModel](../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets) 中的调用点 |
| 生成文件缺少枚举 | 先确认 `ffi_export.d.ts` 中有该类，再检查是否通过 Hvigor 构建。缺少识别特征的类会被跳过 |
| 升级 AKInterop 后枚举消失或报“无法完整解析” | 对照新声明检查识别规则。识别到部分成员但数量与静态成员数不符时，脚本会中止构建。将新格式补入[生成器测试](../../harmonyApp/tests/generateSharedEnums.test.mjs)，在 `harmonyApp/` 运行 `node --test tests/generateSharedEnums.test.mjs` 后重建并核对生成文件 |
| Gradle 找不到 `syncOhosDebug` | 确认使用 `ohosShared/` 下的 Wrapper |
| ArkTS 找不到模块或函数 | 检查生成的 `ffi_export.d.ts` 和两份 `oh-package.json5`，再核对导出注解 |
| HAP 已生成，想确认实际运行效果 | 检查包内是否包含设备架构对应的两份动态库。在独立调试包中断网发送两条虚构笔记，编辑其中一条，结束进程并重启核对正文、标签和顺序 |

设备加载、持久化和异常恢复见 [v0.5 任务清单](../specs/v0.5/tasks.md)。v0.4 技术验证页及其专用接口已移除，历史记录见[验收清单](../specs/v0.4/tasks.md)和[鸿蒙接入评估](v0.4.md)。
