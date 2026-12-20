# LazyNotes v0.1 · 第三阶段 · TimelineStore 开发任务

[功能规格](spec.md) · [实施计划](plan.md) · [第二阶段仓储契约](../02-local-storage/spec.md)

**状态**　TL01–TL18 已完成并通过验证（后续设备记录见[第四阶段验收](../04-native-timeline/tasks.md)）。括号内列出前置任务。TS01b 单独记录，共 15 个场景。本阶段只做共享状态和最小平台接入，保留现有预览首页。

## 一、读取时间线

- [x] **TL01 建立状态模型与测试环境（无前置）**　在 commonMain 的 timeline 包定义 TimelineState、NoteRow、Confirmation、TimelineError 和 TimelineStore。对外提供只读快照。commonTest 使用可控假仓储、固定 UUID、时钟、时区和测试协程作用域。验证能独立控制查询通知与写入返回，并记录订阅数、写入参数和调用次数。
- [x] **TL02 区分加载、失败和空态（TL01）**　订阅 NoteRepository，保留仓储顺序和稳定 ID，游客标题为「懒人笔记」。延迟首次查询时显示加载，异常时提示「加载失败，点击重试」，仅在成功读取零条后显示空态。运行 TS01 的首次加载部分。
- [x] **TL03 实现手动读取重试（TL02）**　重试前取消旧观察，忽略失效订阅的迟到通知。刷新失败保留列表和输入，允许继续输入，暂停新写入。重试成功恢复操作。用假仓储验证连续点击重试后仅有一个有效订阅，完成 TS01，预演 TS01b。

## 二、发送与定位

- [x] **TL04 校验输入与提交资格（TL03）**　普通输入只更新原生草稿，提交时传入完整正文。拒绝空串和纯空白，保留多行、缩进及 `#词`。核对 TS02 新增分支的仓储参数，确认输入变化不重建列表。
- [x] **TL05 实现单次发送与失败重试（TL04）**　生成 UUID 和创建时间，立即清空输入，允许连续发送。失败气泡支持手动重试，进行中忽略重复重试。确认用户未再次操作前没有新写入。运行 TS03 和 TS05 新增分支。
- [x] **TL06 验证查询和写入的先后顺序（TL05）**　分别让列表和写入结果先到。新建时立即定位，查询按 ID 接管气泡，不重复清空输入。模拟 C 已写入但刷新失败，再输入 D 并重试读取。确认 C 只写一次，D 仍在输入区。运行 TS04 和完整 TS01b。
- [x] **TL07 处理定位与回执（TL06）**　首次成功加载非空列表时定位末条。新增成功后保留目标 ID，等该行出现再由页面定位。只接受当前目标的回执。用 TS12 验证迟到回执、普通刷新和重订阅均不重复滚动。

## 三、编辑和删除

- [x] **TL08 实现编辑切换与取消（TL04）**　已有输入时切换目标先确认丢弃，拒绝保留原状态，继续前核对目标仍存在。取消编辑不恢复已丢弃的文字。运行 TS06。
- [x] **TL09 区分主动重选与自动刷新（TL08、TL07）**　编辑 A 时将「周六」改为「周日」。自动刷新仍显示「周日」，主动重选 A 则直接恢复「周六」，不弹窗、不写库。保存只更新原 ID，失败保留编辑状态，成功不滚底。运行 TS07 及 TS02、TS05 的编辑分支。
- [x] **TL10 实现删除确认（TL09）**　确认绑定目标 ID，取消不写库，重复确认只删除一次。删除其他笔记时保留当前输入，主动删除编辑目标成功后退出编辑。失败后重新删除仍需确认。运行 TS08 和 TS05 删除分支。
- [x] **TL11 处理目标消失（TL10）**　不维护 `editingTargetMissing` 预判状态；编辑或删除提交时仓储返回 false 则报告 `MissingNote`，若目标为当前编辑项则清空草稿与编辑态（不补插），删除其他笔记缺失时不清空当前编辑。运行 TS09。

## 四、时间分组

- [x] **TL12 实现时间提示计算（TL02）**　以创建时间和当前时区决定分组。首条显示，同日相隔 300000 毫秒不显示，300001 毫秒显示。验证 23:59 到次日 00:01 必须分组。运行 TS10。
- [x] **TL13 处理相邻记录和日期变化（TL12、TL11）**　删除 10:04 的记录后，10:08 相对 10:00 应显示时间。用固定时钟模拟午夜、跨年、时区切换和恢复前台。核对今天、昨天、今年与往年的显示类别，跨年时昨天优先。运行 TS11。

## 五、生命周期与双端接入

- [x] **TL14 验证 Store 关闭与重建（TL11）**　关闭时取消自身观察与任务，取消不报告写入失败，不关闭进程级数据库。分别在输入、编辑、等待确认时关闭并复用同一仓储重建。确认已保存笔记仍在，输入、编辑和确认状态重置。运行 TS14。
- [x] **TL15 验证 Android 订阅（TL14）**　通过平台入口创建 Store，使用最小页面持有者收集 StateFlow。重复进入前取消旧收集，验证立即读到最新值、取消后无回调、另一订阅仍有效、释放后停止观察。记录 TS13 的 Android 结果。
- [x] **TL16 验证 Swift Export 订阅（TL14）**　通过 Kotlin 2.5 Swift Export 直接导出 `TimelineStore.state: StateFlow<TimelineState>`。在 Swift 端用 `state.value` 读取初始快照、在 `@MainActor` `Task` 中消费 `state.asAsyncSequence()`，验证主线程隔离、弱捕获、重复取消、重新进入与 `close()` 后停止更新且需取消 `Task`。检查公开接口没有暴露 Room 类型。记录 TS13 的 iOS 结果，Kotlin 测试不能替代 Swift 调用。

## 六、回归与交付

- [x] **TL17 回归共享行为与本地存储（TL13、TL15、TL16）**　运行全部 15 个状态场景，并在 Android 和 iOS 的真实 Room 临时文件上复跑 S01–S08。检查 schema v1 无变化。核对测试报告中的实际执行、跳过和失败数量。
- [x] **TL18 独立构建与验收归档（TL17）**　分别验证 shared、Android 组合构建和 Xcode Swift Export 构建。填写下表，记录设备、系统、测试任务、报告位置及未覆盖项。编译成功和运行通过分别记录。

## 2026-12-19 实施记录

- 使用 Kotlin 2.5.0 独立编译器、JBR 25、JVM 17 目标、本地真实依赖和已有 Room KSP 生成代码。JUnit 通过 21 项，包含 TimelineStoreTest 18 项、AndroidCalendarTest 和 AndroidStateTest 各 1 项、既有 TimelinePreviewTest 1 项。新增 20 项连续重复 10 轮通过。状态测试使用可控假仓储。
- Kotlin/Native 编译 iosArm64 和 iosSimulatorArm64 的共享代码及测试为 KLIB。两个目标均复用已有 iosArm64 的 Room 生成源码，仍需用 Gradle 验证各自的 KSP 生成与链接。
- 用本地 Kotlin Swift Export 从生产 KLIB 生成接口，用 Swift 6 对 Debug 应用入口及订阅检查进行类型检查。公开接口未发现 Room 或 Flow。尚未运行 Swift 调用。
- 5 项设计 SQL 测试通过，schema v1 无文件变化。本轮未运行双端 Room 测试。默认 Gradle 缓存锁不可写，切换临时缓存后守护进程监听端口被拒绝，shared、Android 应用与 Xcode 构建脚本均受阻。
- 恢复构建后先运行 AndroidTimelineTest.ts13CollectorLifecycle。在 Xcode 的 Debug Scheme 中添加启动参数 `-checkTimelineStore`，运行并确认控制台出现 `TS13 Swift Export OK`。随后复跑 S01–S08 并记录系统版本。

### 2026-12-19 验收补充（解除沙箱限制后实测）

- **接口调整回归**：已改用 Kotlin 2.5 Swift Export 直接导出 `TimelineStore.state: StateFlow<TimelineState>`（移除 `TimelineSubscription`、`watch()` 与 Android 扩展属性）；已移除 `editingTargetMissing` 与 `deletingId`（提交返回 `MissingNote` 时清空当前目标草稿与编辑态）。并按 `AGENTS.md` 补全 `timeline` 与 `notes` 包注释。
- **Android 真机**：`V2458A`（`10AF4G0KY70026N`，Android 17 / API 37）执行 `:shared:connectedAndroidDeviceTest`，28/28 通过（0 跳过、0 失败），含 `AndroidTimelineTest.ts13CollectorLifecycle`、`AndroidNotesTest`（S01–S08）、`TimelineStoreTest`（18 项）、`TimelinePreviewTest`（1 项）。报告：`shared/shared/build/outputs/androidTest-results/`。
- **共享检查与 iOS 模拟器**：带 `DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer` 执行 `:shared:check :shared:iosSimulatorArm64Test :shared:compileKotlinIosArm64` 全部通过。`:shared:testAndroidHostTest` 21/21 通过（0 跳过、0 失败），报告：`shared/shared/build/test-results/testAndroidHostTest/`；`:shared:iosSimulatorArm64Test` 27/27 通过（0 跳过、0 失败），含 `IosNotesTest`（S01–S08）、`TimelineStoreTest`（18 项）、`TimelinePreviewTest`（1 项），报告：`shared/shared/build/test-results/iosSimulatorArm64Test/`。
- **iOS Swift Export 运行验证**：`xcodebuild`（iOS Simulator arm64）构建成功，确认 `shared/shared/build/SwiftExport/iosSimulatorArm64/files/LazyNotesShared/LazyNotesShared.swift` 导出 `TimelineStore.state: any KotlinCoroutineSupport.KotlinTypedStateFlow<...TimelineState>` 且无 Room 或内部仓储类型暴露；在 `iPhone 17` 模拟器（iOS 27.0，`F462801C-BFB8-4E06-B69F-AAD4184E1821`）以 `-checkTimelineStore` 启动 `com.lazynotes.ios`（`--console-pty`），控制台输出 `TS13 Swift Export OK`。
- **独立构建与 Schema**：`androidApp` `:app:assembleDebug` 构建成功（7s）；`compileKotlinIosArm64` 编译成功；`git status -s -- shared/shared/schemas` 与 `git diff HEAD -- shared/shared/schemas` 均为空，schema v1 无变化。
- **未覆盖项**：尚未在最低系统 Android API 26、iOS 18.x 及 iOS arm64 真机上运行测试。

## 验证入口

从项目根目录执行。先枚举实际测试任务，再按设备环境执行。Android 设备测试需连接测试设备，Swift 订阅需在可运行的模拟器或真机上验证。

```sh
(cd shared && ./gradlew :shared:tasks --all)
(cd shared && ./gradlew :shared:check :shared:iosSimulatorArm64Test :shared:compileKotlinIosArm64)
(cd shared && ./gradlew "${ANDROID_DEVICE_TEST_TASK:?请设置已确认的 Android 设备测试任务完整路径}")
(cd androidApp && ./gradlew :app:assembleDebug)
(cd iosApp && xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build)
git diff HEAD -- shared/shared/schemas
git status --short -- shared/shared/schemas
```

## 验收记录

| 场景 | 验证任务 | 结果与证据 |
| --- | --- | --- |
| TS01 首次读取与重试 | TL02、TL03 | JVM 通过，TimelineStoreTest.ts01ReadAndRetry |
| TS01b 刷新失败不重发 | TL03、TL06 | JVM 通过，TimelineStoreTest.ts01bRefreshDoesNotResend |
| TS02 正文校验 | TL04、TL09 | JVM 通过，TimelineStoreTest.ts02Text |
| TS03 连点防重 | TL05 | JVM 通过，TimelineStoreTest.ts03DoubleSubmit |
| TS04 查询与写入乱序 | TL06、TL07 | JVM 通过，TimelineStoreTest.ts04BothOrders |
| TS05 三类写入失败 | TL05、TL09、TL10 | JVM 通过，TimelineStoreTest.ts05WriteFailures |
| TS06 丢弃确认与取消 | TL08 | JVM 通过，TimelineStoreTest.ts06Discard |
| TS07 主动重选与原位编辑 | TL09 | JVM 通过，TimelineStoreTest.ts07Reselect |
| TS08 删除确认 | TL10 | JVM 通过，TimelineStoreTest.ts08Delete |
| TS09 目标消失 | TL11 | JVM 通过，TimelineStoreTest.ts09MissingAndOwnDelete |
| TS10 五分钟与跨日 | TL12 | JVM 通过，TimelineStoreTest.ts10Boundary |
| TS11 删除与时间环境变化 | TL13 | JVM 通过，TimelineStoreTest.ts11TimeChange |
| TS12 定位回执 | TL07 | JVM 通过，TimelineStoreTest.ts12Scroll |
| TS13 订阅与取消 | TL15、TL16 | 通过。Android 真机 `V2458A`（Android 17 / API 37）`AndroidTimelineTest.ts13CollectorLifecycle` 通过；JVM `AndroidStateTest` 通过；iOS 模拟器 `iPhone 17`（iOS 27.0）`-checkTimelineStore` 输出 `TS13 Swift Export OK`（无 Room/内部类型暴露） |
| TS14 关闭重建无草稿 | TL14 | 通过。JVM、Android 真机、iOS 模拟器 `TimelineStoreTest.ts14Recreate` 均通过 |
| S01–S08 仓储回归与 schema v1 | TL17 | 通过。Android 真机 `AndroidNotesTest` 8/8 通过（`shared/shared/build/outputs/androidTest-results/`）；iOS 模拟器 `IosNotesTest` 8/8 通过（`shared/shared/build/test-results/iosSimulatorArm64Test/`）；`testAndroidHostTest` 21/21、`connectedAndroidDeviceTest` 28/28、`iosSimulatorArm64Test` 27/27（均 0 跳过、0 失败）；`shared/shared/schemas` 无变化 |
| 独立构建及最低系统覆盖 | TL18 | 构建通过：`shared` `:shared:check` + `:shared:compileKotlinIosArm64`、`androidApp` `:app:assembleDebug`、`iosApp` `xcodebuild`（iOS Simulator arm64）。未覆盖：Android API 26、iOS 18.x 及 iOS arm64 真机运行 |
