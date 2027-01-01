# v0.5 · 鸿蒙功能对齐

[版本规划](../../roadmap.md) · [跨平台验收场景](../../PRD.md) · [构建与测试](../../../harmonyApp/README.md)

**下一步**　[04 文字与标签同步](#04-文字与标签同步)已完成 04.1 模拟云端验收，接下来验证 **04.2 失败与冲突**。真实 CloudBase 跨端联调、游客合并数量与切号隔离复验、系统相册选图成功仍待补齐。

每次选一个单元，先描述用户操作和预期结果，自己画出状态与事件的流向，再动手实现。用一次正常操作和一次异常或取消操作验证结果。复盘时合上代码，尝试解释本单元的关键行为。功能按实测结果勾选，个人学习进度单独记录。

## 各阶段的 UI 验收条件

每个阶段交付页面时，对照 Android 和 iOS 已上线的相同状态，核对布局、配色、文案、可用操作、错误恢复及返回行为。使用相同虚构数据留存浅色、深色和关键状态截图，标明实测设备与尚未验证的差异。允许系统字体、导航栏、安全区和系统弹窗遵循平台习惯。未接入的入口继续隐藏。

## 01 游客时间线

- [x] 页面独占 KMP TimelineStore。前台订阅、后台停止收集、恢复时接收最新状态，销毁关闭会话。
- [x] 发送、时间分组、标签展示、长按复制、原位编辑、取消编辑、放弃草稿确认和直接删除。
- [x] 复用共享输入校验。支持读取重试、失败气泡重试和滚动请求确认。
- [x] 系统键盘、深浅色切换、长列表滚动和保存失败重试。
- [x] 1,000／1,001 字和去重后 9／10 个标签边界。
- [x] 对照三端空态、带标签列表、编辑、加载失败、保存失败和放弃草稿确认。核对头像、气泡、菜单、输入栏、键盘和重试路径。
- [x] 最低安装版本升至 HarmonyOS 6.0.0（API 20），目标 SDK 保持 26.0.1。核验 HAP 声明、双架构动态库和 API 26 模拟器上的标签布局。
- [x] 移除 v0.4 验证页和专用导出，按三端相同职责整理时间线目录、组件和事件，独立观察草稿。
- [x] AKInterop 直接导出 `TimelineState` 和输入反馈。ArkTS 通过 `sharesRowsWith` 复用已有数组，只在订阅首帧和列表引用变化时读取完整列表。

### 2026-12-28 · 01 调用方管理状态订阅

- [鸿蒙会话](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt)通过 [`StateFlow<T>.observe`](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/platform/FlowSubscription.kt) 返回独立的 `FlowSubscription`。[页面模型](../../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets)在隐藏或桥接重试时取消自己的订阅。首帧同步触发退出或重新订阅时，迟到的句柄只取消自身。关闭会话会结束剩余订阅。
- DevEco Node.js 24 测试 43/43 通过。Arm64 和 x64 Kotlin 测试编译、Debug HAP 构建及 TypeScript 严格检查通过，双架构生成的声明与宿主一致。
- API 26 Arm64 Mate 90 Pro 模拟器使用独立测试包和虚构笔记，动态库内执行 4 项通用订阅、9 项鸿蒙时间线和 6 项输入反馈测试通过。跨语言验证覆盖并发订阅、完整首帧、重复取消、全部退订后回填草稿、恢复订阅和关闭后空句柄。未在真机、API 20 或 x64 上运行。

### 2026-12-28 · 01 会话草稿回调与前台状态订阅

- [鸿蒙会话](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt)通过 `createTimelineStore` 接收草稿回调函数，`observeTimeline` 只收集状态。每次订阅首帧都传完整列表。
- [页面模型](../../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets)在隐藏期间仍接收保存成功的清空指令，恢复时不重放。关闭后忽略旧会话回填。
- DevEco Node.js 24 测试 42/42 通过。Arm64 和 x64 Kotlin 测试编译、Debug HAP 构建及映射生成声明的 TypeScript 严格检查通过。
- API 26 Arm64 Mate 90 Pro 模拟器使用独立测试包和虚构笔记，动态库内执行 4 项通用订阅测试和 10 项时间线测试通过。跨语言检查覆盖回填、重选、隐藏期间保存、恢复首帧、列表复用和关闭。未在真机、API 20 或 x64 上运行。

### 2026-12-28 · 01 订阅直接推送状态和草稿（早期实现）

- [鸿蒙会话](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt)移除 `read()`。当时的前台订阅通过 `onStateChanged(update)` 推送状态，每次订阅的首帧和列表引用变化时传完整数组，其他更新复用原列表。
- [页面模型](../../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets)通过 `onReplaceDraft(text)` 独立接收草稿。重选同一条笔记时，即使状态没有变化，也会回填原文并重新聚焦。此阶段曾在恢复订阅时补发隐藏期间的最后一次替换指令，后续改为会话即时交付。
- DevEco Node.js 24.14.1 测试 39/39 通过。Arm64 和 x64 的 Kotlin 测试编译、Debug HAP 构建及映射生成声明的 TypeScript 严格检查通过。临时将 DevEco 模板的检查范围扩展到 `.ts`，桥接和页面模型文件在改动前后均有 20 项 `no-unsafe-*` 报告。
- API 26 Arm64 Mate X8 模拟器使用独立测试包和虚构数据。在动态库内执行 10 项 Kotlin 时间线测试通过，跨语言验证覆盖连续发送、列表复用、编辑与取消、后台保存、重订阅、删除和关闭后停止回调。页面实测重选回填、原位保存和前后台保留草稿。未单独运行 `test.kexe`，未覆盖真机、API 20 或 x64 运行。

### 2026-12-28 · 01 时间线回调订阅（早期实现）

- [鸿蒙会话](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt)改用 `TimelineObserver.onStateChanged()` 通知未读状态。[页面模型](../../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets)在操作返回后同步读取草稿，隐藏时退订，忽略旧观察者的回调。
- DevEco Node.js 24.14.1 测试 37/37 通过。Arm64 和 x64 的 Kotlin 测试编译及 Debug HAP 构建通过，两种架构生成的声明一致。独立 `test.kexe` 缺少 AKInterop 和 SQLite 链接符号，改用隔离测试包在 Arm64 动态库内执行，8 项时间线测试及跨语言回调检查通过。
- API 26 Mate 90 Pro 模拟器使用虚构笔记验证。编辑和重选同一条笔记均回填原文并唤起键盘。收起键盘后发送、取消编辑或保存均未再次唤起。发送后继续输入，切换前后台保留新草稿。未在真机、API 20 或 x64 上运行。

### 2026-12-28 · 01 会话生命周期和数据空间

- [createTimelineStore](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt) 创建游客空间的 Store，页面通过 observeTimeline 订阅快照。三端共用[输入反馈](../../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineFeedback.kt)。[仓储入口](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/notes/OhosNotes.kt)在 IO 线程取得进程数据库。图片缓存与地址解析移到 [core/image](../../../harmonyApp/entry/src/main/ets/core/image)，展示组件留在 `ui/component`。
- [页面模型测试](../../../harmonyApp/tests/TimelineViewModel.test.mjs)复现了关闭后立即重开时仍保留旧编辑目标和写入权限的问题。修复后 DevEco Node.js 24.14.1 测试 33/33 通过。Arm64 和 x64 Kotlin 测试编译、Debug HAP 构建通过，ArkTS 声明与调整前一致，双架构 Room 六表 v1 与基线一致。
- API 26 Arm64 Mate X8 模拟器使用独立测试包和虚构数据。动态库内执行 8 项时间线测试及空库、离线、正文、重复写入、恢复 5 个 Room 场景通过。确认账号空间写入对游客不可见。发送带标签笔记、编辑回填、前后台草稿保留、关闭后重开和重新加载通过。未执行独立 `test.kexe`，未覆盖真机、API 20 或 x64 运行。

### 2026-12-28 · 01 时间线完整数组（早期实现）

- **读取**　[鸿蒙会话](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt) 通过 `read()` 读取最新状态。当时的列表转换与 iOS 共用 `sharesRowsWith`。首次读取、重新订阅和列表引用变化时返回完整的类型化数组。未提供 `rows` 时保留原数组，空数组清空列表。
- **显示**　当时由桥接层将各行转为本地数据。[TimelineList](../../../harmonyApp/entry/src/main/ets/feature/timeline/components/TimelineList.ets) 用笔记 ID 和展示内容生成列表键。已删除两端的版本管理、差异计算和行合并。
- **构建与测试**　DevEco Node.js 24.14.1 测试 31/31 通过，Arm64 和 x64 Kotlin 测试编译、Debug HAP 构建通过。独立测试包内的 Arm64 动态库执行 8 项 Kotlin 时间线测试通过。实测首次和重新订阅读取完整数组，连续读取同一状态时 `rows` 为 `undefined`。
- **模拟器**　API 26 Arm64 Mate X8，临时入口使用虚构笔记。进入编辑时数组引用不变，保存后同一 ID 的正文刷新，重启后正文和标签仍在，删除最后一条回到空态。连续发送 12 条后定位到第 12 条，翻回首条再连续发送 12 条后定位到第 24 条。另用同一 ID 的虚构行复查时间头、标签和失败重试按钮刷新。未验证 API 20、真机或 x64 运行，未重测大列表耗时。

### 2026-12-28 · 01 时间线页面状态与重复通知

- [TimelineViewModel](../../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets) 将 7 个页面字段合并为只读的 `TimelineUiState`，列表、草稿和焦点请求独立更新。当时的桥接层 每个原生属性只读一次，页面字段相同时复用原对象。[鸿蒙会话](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt) 根据状态引用和未消费的草稿过滤同步读取后的重复通知。
- 在 API 26 Arm64 模拟器的独立 Debug 包中，依次执行滚动回执、弹出确认、取消确认、再次弹出、确认编辑、重选同一条、取消编辑和进入编辑。每次操作后等待 100 ms，统计当时的页面读取调用。优化前依次为 2、2、2、2、3、2、3、3 次，共 19 次。优化后每项 1 次，共 8 次。计数不包含初始化、异步保存或渲染耗时。
- Node.js 24 测试 29/29，覆盖引用复用、已排队通知、原生属性读取次数及读取中断后的恢复。双架构 Kotlin 测试编译和 Debug HAP 构建通过，独立包执行 8 项 Kotlin 时间线测试通过。模拟器检查了标签、发送、草稿确认与取消、重复编辑聚焦、编辑保存和前后台草稿保留。未在 API 20、真机或 x64 上运行。

### 2026-12-28 · 01 旧版增量桥接实验（已移除）

下表保留历史实验数据。当时的类型化接口只传递变化行，结果不适用于当前完整数组方案。

- **验证**　DevEco Node.js 24 测试 26/26，覆盖版本恢复、行复用与原生属性读取次数。Arm64、x64 Debug 库与 HAP 构建通过。DevEco 模板 Lint 检查 ArkUI，0 个错误，16 条组件建议。两种架构的 Kotlin 测试源码编译通过，8 项时间线测试在独立包内的 Arm64 动态库执行通过。模拟器验证了标签计数、发送、放弃草稿确认、编辑、删除、相邻时间头、前后台草稿保留及重启后的持久化。未覆盖 API 20、真机和 x64 运行。
- **桥接微基准**　API 26 Arm64 模拟器，独立 Debug 包同时编入旧 JSON 和新类型化接口。每条虚构笔记 80 字、2 个标签，每组预热 10 次，采样 60 次，重复 3 轮。下表为从发起跨语言读取到 ArkTS 完成解析或合并的耗时，单位 ms。排除数据构造、数据库、通知调度、列表键和渲染。

| 场景 | 原 JSON 中位数 | 旧增量接口中位数 | 原 JSON P95 | 旧增量接口 P95 |
| --- | ---: | ---: | ---: | ---: |
| 100 条，仅末行保存状态变化 | 1.806 | 0.052 | 5.718 | 0.196 |
| 300 条，仅末行保存状态变化 | 5.331 | 0.075 | 8.375 | 0.093 |
| 1,000 条，仅末行保存状态变化 | 17.628 | 0.173 | 23.869 | 0.204 |
| 1,000 条，列表不变 | 0.017 | 0.014 | 0.030 | 0.035 |
| 1,000 条，完整读取 | 17.914 | 9.418 | 20.760 | 12.194 |

### 2026-12-28 · 01 目录与组件整改

- **入口与事件**　保留 `pages/Index`，正式功能集中在 [feature/timeline](../../../harmonyApp/entry/src/main/ets/feature/timeline)。`Index` 绑定页面事件并向 `TimelineScreen` 传入展示字段和回调，页面模型调用会话的具名方法。确认框、气泡长按交互和菜单各自独立。原游客数据库路径及 Room 结构不变。
- **输入与列表**　在临时副本用 `@Watch` 观察 `TimelineList.rows`。编辑时逐次输入「甲」「乙」「丙」，相同列表的更新通知由 3 次降至 0 次。新建时同样为 0 次。保存后同一 ID 的气泡立即更新，保留标签。
- **模拟器**　API 26 Arm64 独立包 `com.lazynotes.route0528` 使用虚构数据。检查浅色和深色、默认头像、短标签与折行、复制后粘贴仅有正文、放弃草稿的两种选择、编辑聚焦与取消、删除、切换前后台和重启。临时注入首次读写失败，读取重试恢复列表，图标和菜单分别重试写入，保留下一条输入，重启后每条仅一份。移除注入和监测后重新构建，复查发送、编辑回填、取消和重启。
- **构建与测试**　DevEco Node.js 24 测试 22/22。未签名 Debug HAP 包含 Arm64、x64 的共享库和图片库，生成声明只含 7 个时间线接口。DevEco 模板规则检查 ArkUI，0 个错误，16 个组件使用建议，涉及独立组件和预览。两架构 Kotlin 测试源码编译通过。Mac 链接独立 `test.kexe` 时缺少 AKInterop 和 SQLite 符号，改在临时副本将 4 项时间线测试和 5 项仓储契约测试编入 Arm64 动态库，在模拟器应用进程内执行，9/9 通过。

### 2026-12-28 · 01 三端 UI 验收与 SDK 升级

阶段 01 已交付的游客功能通过本轮对照。Android `medium_phone`、iOS 27.0 iPhone 17e 和 HarmonyOS 26.0.1 Mate 90 Pro（Arm64）均使用模拟器。Android 和 iOS 在临时副本中挂载原生组件，鸿蒙独立包 `com.lazynotes.uitl0528` 使用对应虚构数据。截图按相同高度并排展示，保留各端屏幕比例。系统字体、可用宽度、换行位置、安全区及原生弹窗样式有差异。

| 三端截图 | 核对结果 |
|---|---|
| [首次打开](../../screenshots/v0.5/empty.png) | 居中标题、空态图标、两行提示和底部输入栏一致。鸿蒙搜索和更多入口留到 02。 |
| [带标签列表](../../screenshots/v0.5/populated.png) | 跨日时间头、右侧默认头像、绿色气泡和标签顺序一致。自定义头像留到 03。 |
| [深色编辑](../../screenshots/v0.5/editing.png) | 高亮原气泡，回填正文，显示取消和保存。 |
| [首次加载失败](../../screenshots/v0.5/failed.png) | 居中显示错误和重试。已有数据时保留列表并显示重试横幅。 |
| [保存失败和写入中](../../screenshots/v0.5/saving.png) | 第一条可重试本地保存，第三条显示写入进度。第二条已写入本机，鸿蒙云端失败标记留到 04。 |
| [放弃草稿确认](../../screenshots/v0.5/dialog.png) | 弹窗文案和两个操作一致。取消保留草稿，继续编辑回填所选正文。 |

- **真实入口**　升级后在原独立测试包读取 300 条长列表。发送含重复标签的草稿，去重后 9 个标签保持顺序。短标签按内容收缩，超长标签内部折行，后续标签另起一行。长按编辑自动聚焦，正文追加井号后保存，重启仍保留正文和原标签。普通菜单提供复制、编辑、删除，写入失败时编辑换成重试，只读时仅可复制。
- **异常回归**　同轮升级前在独立副本注入首次读取和指定笔记首次写入失败。加载重试恢复列表，红色图标和长按菜单均能重试保存，下一条草稿保留，重启后每条仅一份。翻阅到第 283 条时弹出键盘保留阅读位置，发送后定位最新记录。
- **构建与测试**　DevEco Node.js 24.14.1 测试 19/19 通过。未签名 Debug HAP 的最低 API 为 20、目标 API 为 26，包含 Arm64 和 x64 的 `libkn.so` 与 `libc++_shared.so`。临时副本开启 Code Linter 的 API 兼容性检查，API 20 无兼容错误，改回 API 17 时能检出 `wrapContent`。Kotlin 两架构测试编译通过。4 项 `OhosTimelineTest` 在独立副本编入 Arm64 动态库，由模拟器逐项调用通过，未运行独立 `test.kexe`。
- **覆盖限制**　本轮未在 API 20、鸿蒙真机或 x64 设备运行。最低版本运行验证保留在发布前清单。

### 2026-12-28 · 01 功能回归

Mac 上 Arm64、x64 共享库同步和未签名 Debug HAP 构建通过。DevEco Node.js 24.14.1 测试 16/16 通过。设备验证使用 API 26 Arm64 模拟器与独立包名 `com.lazynotes.check0528`，仅写入虚构笔记。

- **键盘与编辑**　用系统中文键盘选词、回车换行并发送，标题和笔记保持可见。长按编辑后原气泡高亮，输入框自动聚焦。保存后页面即时更新，强停重启后正文和顺序一致。删除最后一条后恢复空态，重启仍为空。
- **长列表与主题**　临时入口预置 300 条笔记。首屏定位末尾，向上翻阅后发送回到最新气泡。换回原入口复测，弹出键盘时列表末尾仍可见，翻阅旧笔记时保持阅读位置，编辑时能看到目标。系统浅色切到深色，再切回浅色，编辑内容和高亮保留。
- **失败重试**　仅在临时工程副本让指定笔记首次写入仓储时抛错。失败气泡保留正文和标签。输入下一条草稿，点击失败气泡左侧的重试按钮，错误消失，草稿不变。强停重启后该笔记仅一条，标签完整。
- **输入与复制**　1,001 字和 10 个不同标签分别提示超限、禁用发送并保留输入。删去多余字符后，1,000 字加 9 个标签和一个大小写重复标签可以发送。重启后显示 9 个标签，长按复制并粘贴到输入框，逐字核对 1,000 字正文，不含时间和标签。

### 2026-12-26 · 本地回归

Mac 上双架构动态库与 Debug HAP 构建通过。DevEco Node.js 24.14.1 测试 14/14，其中新增 4 项覆盖输入、订阅与重试。

API 26 Arm64 模拟器使用独立测试包 `com.lazynotes.verify05`。输入法首次使用需要接受服务条款，本轮通过临时入口预填草稿，未测试键盘。点击发送，长按复制显示成功提示，编辑回填、取消、放弃草稿确认和直接删除通过。未读取系统剪贴板核对内容。

临时入口调用页面模型连续发送两条，编辑第一条后暂停并恢复订阅。页面立即显示新正文，正文内的井号按字面保留，原标签与两条笔记顺序不变。强停重启复查一致。1,001 字提示减少 1 字。复测同一 ID 的正文更新时，须同时核对屏幕与持久化结果。

### 01 复盘

用「发送 A，立即输入 B，A 保存失败后重试」串起已有实现。先预测每一步的输入框内容、气泡状态和写入目标，再对照[页面模型测试](../../../harmonyApp/tests/TimelineViewModel.test.mjs)验证。

1. 对照[时间线组件分工](../../../harmonyApp/README.md#游客时间线)，从输入栏跟到 [TimelineViewModel](../../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets)，找到输入校验、提交和重试分别读取的值。
2. 沿 [TimelineViewModel](../../../harmonyApp/entry/src/main/ets/feature/timeline/TimelineViewModel.ets) 追到 [OhosTimeline](../../../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt)，区分同步清空草稿的回调和稍后到达的保存状态。对照 [TimelineState](../../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineState.kt)，分别判断发送、保存和滚动回执是否需要读取完整数组。
3. 合上代码，画出从输入到列表更新的过程。能解释重试为什么只写 A、B 为什么还在，以及页面隐藏与销毁的区别，就可以进入 02.1。

## 02 个人主页、标签与检索

沿用[个人主页导航](../../PRD.md#02页面与导航)，由个人主页承接原「聊天信息」的入口。先用虚构数据完成预览，功能可用后再开放对应入口。检索和标签规则复用共享层。

- [x] **02.1 游客态个人主页布局**　独立拆分身份卡片与操作行，用虚构数据预览浅色、深色和零计数。游客显示默认头像与「懒人」，首页标题保持「懒人笔记」。预览不打开数据库。
- [x] **02.2 页面导航与返回**　从顶栏「更多」和气泡头像进入同一个个人主页，接入游客笔记数与标签数。返回后输入和阅读位置不变。反复进出及切换前后台，确认时间线没有重复订阅。
- [x] **02.3 标签管理列表**　从个人主页进入「标签管理」，展示名称和关联笔记数。区分加载中、空列表与读取失败，失败后可重试。未保存的笔记不计数。
- [x] **02.4 重命名与删除**　用弹窗处理重名、取消和确认。删除前显示影响数量，确认后保留正文。按 S02 验证两条笔记的标签与未分类状态。
- [x] **02.5 笔记标签编辑**　长按已保存的笔记，在标签面板多选、移除或新建标签。取消不改原记录，保存后重启仍有效。验证去重后 9／10 个标签的边界，以及最后一个关联解除后的清理。
- [x] **02.6 关键词搜索**　顶栏搜索和个人主页「查看聊天记录」进入同一页面。断网连续修改关键词，结果只对应最新条件，按创建时间倒序排列。空结果可清除条件，读取失败可重试。
- [x] **02.7 组合筛选**　从气泡标签或标签管理进入搜索时预选该标签。按 S01 验证多标签交集、未分类互斥、关键词与日期组合，覆盖自定义起止日、跨日和时区变化。
- [x] **02.8 返回定位与高亮**　按返回键时回到来源页，保留首页输入和阅读位置。点击结果直接回首页，按笔记 ID 定位并短暂高亮。重复选择屏外笔记不反复跳动，目标已删除时给出提示。

### 2027-01-01 · 02.8 返回定位与高亮

Mate 90 Pro Arm64 模拟器独立测试包写入 28 条虚构笔记，首页保留草稿「明天去图书馆」。第 5 条「周末骑行路线，记得带相机 #户外」初始在屏外。测试包临时指定深色，正式包跟随系统。

- **普通返回**　从时间线、个人主页、标签管理进入搜索，系统返回键分别回到原页。首页从气泡标签进入再返回，草稿仍在。对比首页搜索前后的控件树，笔记内容与位置一致。
- **点击结果**　从标签管理选中结果直接回首页。滚走后重新搜索同一笔记，目标位置与首次一致。[浅色](../../screenshots/v0.5/harmony-locate-light.png)和[深色](../../screenshots/v0.5/harmony-locate-dark.png)均显示气泡描边，约 1.5 秒后[高亮消失](../../screenshots/v0.5/harmony-locate-settled.png)，草稿保留。
- **原生结果回传复验**　改用 `popToName` 和 `NavDestination.onResult` 后，从个人主页经标签管理进入搜索，点击结果直接返回时间线并高亮。顶栏普通返回只退一层。重复选中同一目标后，首页控件树与首次定位后相同，输入未丢失。
- **已删除**　仅在测试包中延迟返回，第二个会话在点击后删除目标，首页显示[笔记已不存在](../../screenshots/v0.5/harmony-locate-missing.png)，未高亮相邻笔记。
- **回归**　鸿蒙 Debug HAP 构建成功，DevEco Node.js 24 测试 69 项通过。共享层 Android 主机搜索与时间线相关测试 47 项通过，iOS 模拟器 Arm64 共享层编译通过。Android 与 iOS 界面对照源码，未重新运行。加载及失败时禁用旧结果定位、同帧滚动合并由自动化测试覆盖。

### 2026-12-31 · 02.7 组合筛选

Mate 90 Pro Arm64 模拟器使用移除联网权限的独立测试包，核对权限列表为空。虚构笔记为 A「周末设计 #工作 #灵感」、B「会议记录 #工作」、C「散步」。[浅色](../../screenshots/v0.5/harmony-filters-s01.png)和[深色](../../screenshots/v0.5/harmony-filters-dark.png)展示同一组结果。深色由测试包临时指定，正式包跟随系统。

- **预选与 S01**　新笔记保存后，无需重启即可点击气泡「工作」，显示 B、A。追加「灵感」并选今天，只显示 A。从标签管理点击「灵感」只显示 A，切换近 7 天、近 30 天后仍匹配。
- **互斥与重置**　在[全部标签](../../screenshots/v0.5/harmony-filters-sheet.png)选择未分类，已选标签归零，仅显示 C。再选「工作」并输入 B，只显示 B。顶栏重置恢复三条和全部日期。
- **自定义日期**　未选全时提示补全。[12 月 31 日至 30 日](../../screenshots/v0.5/harmony-filters-dates.png)提示开始日期不能晚于结束日期，保留上次有效结果 A。改为[30 日当天](../../screenshots/v0.5/harmony-filters-empty.png)后无匹配。结束日期延至 31 日，叠加关键词 A 和两个标签，命中 A。
- **日界和时区**　共享层测试使用虚拟时钟跨午夜并切换时区偏移，验证日界变化、关键词与标签保留。鸿蒙路由测试模拟时区广播、隐藏后的迟到回调和前台恢复。未修改模拟器系统时区，也未等待真实午夜。
- **验证**　鸿蒙 Debug HAP、Arm64 与 x64 测试源码、iOS 模拟器 Arm64 共享层编译通过。Node.js 24 测试 64 项和共享层 Android 主机 `*Search*` 测试 13 项通过。独立 Arm64 `test.kexe` 缺少 AKInterop 与 SQLite 链接符号，改在临时 Arm64 动态库中运行两项 `OhosCalendarTest`，跨年日界和非法日期校验均通过。DevEco 工程模板规则检查 ArkTS，0 错误、72 条警告。Android、iOS 界面仅对照源码。

#### 02.7 · Android 界面对齐复验

Mate 90 Pro Arm64 模拟器独立包使用上述三条虚构笔记。对照 Android 源码与[参考图](../../screenshots/search.jpg)，更新输入框、选中描边、日期格式、结果区背景和时间显示。[浅色](../../screenshots/v0.5/harmony-filters-aligned-s01.png)与[深色](../../screenshots/v0.5/harmony-filters-aligned-dark.png)下选择今天、工作和灵感均只显示 A。未重新运行 Android 或 iOS 界面。

- 在[日期倒置](../../screenshots/v0.5/harmony-filters-aligned-dates.png)时切到今天再回自定义，仍显示原草稿。改成[30 日当天](../../screenshots/v0.5/harmony-filters-aligned-empty.png)后清除条件，再打开自定义，起止日均为空。
- 在独立 HarmonyOS 7.0 手机模拟器复验[全部标签面板](../../screenshots/v0.5/harmony-filters-aligned-sheet.png)。从双标签切到未分类，面板和快捷栏同步清空选择。再选工作，未分类取消，关闭后只显示 B、A。测试包仅为面板额外提供一个长标签，确认名称完整换行。
- 结果区按共享层状态展示。刷新期间保留上次结果，已有结果时读取失败显示重试横幅。已选标签、候选标签和结果数组按引用复用。鸿蒙 Debug HAP 构建通过，Node.js 24 测试 65 项与 Android 主机 `*Search*` 测试 14 项通过，iOS 模拟器 Arm64 共享层编译通过。

### 2026-12-31 · 02.6 关键词搜索

Mate 90 Pro Arm64 模拟器使用独立测试包，移除联网权限并核对安装后的权限列表为空。临时入口依次写入「lake old #户外」「coffee」「lake new #摄影」。[浅色](../../screenshots/v0.5/harmony-search-light.png)和[深色](../../screenshots/v0.5/harmony-search-dark.png)使用同组虚构内容，深色由测试包指定。正式包跟随系统。

- **顶栏搜索**　连续输入 l、a、k、e，只显示 lake new、lake old，顺序与创建顺序相反。追加 z 进入[空态](../../screenshots/v0.5/harmony-search-empty.png)，点击「清除条件」恢复全部三条。
- **个人主页**　「查看聊天记录」进入同一页面，输入 coffee 只显示一条。输入框清空按钮恢复三条，返回个人主页。
- **重试**　测试包临时注入[读取失败画面](../../screenshots/v0.5/harmony-search-failure.png)，点击重试保留 coffee 并显示一条。设备未制造真实数据库故障。共享层 `SearchStoreTest.staleQueryAndRetry` 用仓储替身验证旧查询迟到、读取异常与同条件重新订阅。
- **回归**　鸿蒙 Debug HAP 构建成功，Node.js 24 测试 62 项通过。共享层 Android 主机测试按 `*Search*` 筛选的 12 项通过，iOS 模拟器 Arm64 共享层编译通过。Android、iOS 页面仅对照源码。当时鸿蒙在条件变化和读取失败时隐藏旧结果，时间显示完整本地日期，后续调整见 02.7 复验。组合筛选和点击定位分别留到 02.7、02.8。

### 2026-12-31 · 02.5 笔记标签编辑

HarmonyOS 26.0.1 Arm64 Mate 90 Pro 模拟器使用独立测试包。对照 Android、iOS 源码检查长按入口、面板分区、文案及关闭条件，未在双端重新运行。初版使用系统半屏面板，后续改为内容自适应。初版用同一条虚构笔记「周末骑车去湖边」留存[浅色](../../screenshots/v0.5/harmony-note-tags-light.png)、[深色](../../screenshots/v0.5/harmony-note-tags-dark.png)及[超限](../../screenshots/v0.5/harmony-note-tags-limit.png)。深色由测试包临时指定，正式包跟随系统。

- **取消**　长按气泡 → 标签 → 取消勾选两项并添加「周末」 → 取消。重开仍为原来的 9 项。另测系统返回，同样丢弃面板修改。
- **保存**　移除「户外」，重复添加「周末」仍为 9/9。再添加「摄影」出现 10/9 提示，点击保存无效。移除待新建的「摄影」后保存，强停重启仍有 9 项，正文不变，候选中不再有「户外」。
- **清理**　取消全部勾选后以 0/9 保存，个人主页显示 1 条笔记、0 个标签，标签管理显示「暂无标签」。
- **面板生命周期**　时间线通过 `bindSheet` 展示 `NoteTagEditor`，编辑器自管会话。系统返回后重开显示 2/9。移除 1 项并切换前后台，仍显示 1/9。保存后面板自动收起，气泡只保留「灵感」。重开显示 1/9，点击取消正常收起。
- **自适应高度**　Mate 90 Pro 模拟器竖屏高度 2,832 px。空态面板高 830 px，[一行标签](../../screenshots/v0.5/harmony-note-tags-compact.png)高 913 px。键盘弹出后输入框与添加按钮可见。测试包临时提供 90 个虚构候选，滚动区高 480 vp，[滚到最后一项](../../screenshots/v0.5/harmony-note-tags-scroll.png)时标题和保存按钮仍在原位。

正式配置 Debug HAP 构建通过。DevEco Node.js 测试 56/56，覆盖写入结束与保存成功两种通知顺序。共享层 Android 主机测试 148 项通过、3 项 CloudBase 联网测试跳过。读取重试、写入期间关闭拦截和保存失败由自动化测试覆盖，未在模拟器注入故障。

### 2026-12-31 · 02.4 标签重命名与删除

在 HarmonyOS 26.0.1 Arm64 Mate 90 Pro 模拟器使用独立包和虚构笔记。对照 Android 的标签弹窗与 iOS 的改名表单、删除提醒，核对操作、文案和取消行为。鸿蒙使用通用弹窗宿主 [AppDialogHost](../../../harmonyApp/entry/src/main/ets/ui/component/AppDialogs.ets) 承载 ArkUI 原生弹窗。控件树显示 `Dialog`，日志确认弹窗打开时目的页保持订阅。系统处理遮罩和键盘避让，重命名时按返回先收起键盘，再按关闭弹窗，标签管理页保留。

- **重命名**　[长标签折行](../../screenshots/v0.5/harmony-tags-actions.png)后仍可操作。自动聚焦并回填原名。含空格的名称和[同名「灵感」](../../screenshots/v0.5/harmony-tags-conflict.png)均保留输入并提示。取消保留原名，改成「项目」后列表重新排序。
- **S02**　[两条笔记都从「工作」更新为「项目」](../../screenshots/v0.5/harmony-tags-renamed.png)。[浅色](../../screenshots/v0.5/harmony-tags-delete-light.png)与[深色](../../screenshots/v0.5/harmony-tags-delete-dark.png)均显示影响 2 条笔记，深色由临时包指定。取消、点击遮罩和系统返回均不删除。确认后个人主页仍有 2 条笔记，标签数从 2 变为 1。[重启后](../../screenshots/v0.5/harmony-tags-deleted.png)第一条保留「灵感」，第二条无标签，两条正文均保留。
- **数量变化**　临时副本在打开删除弹窗后通过另一时间线会话写入一条同标签笔记。列表更新为 2 条，弹窗仍显示 1 条。第一次确认后[提示数量变化](../../screenshots/v0.5/harmony-tags-count-changed.png)。切到后台再返回，第二次确认后才移除标签，列表显示空态，主页保留 3 条笔记。恢复正式代码后复测长标签改名和删除。
- **读写异常**　仅在临时共享库中模拟读取中断、延迟写入 9 秒和写入失败。点击弹窗内的重试按钮后草稿保留，保存恢复可用。写入时点击遮罩或按返回，弹窗保持打开。写入失败后可修改并重试。保存期间切入后台，写入完成后回到前台，弹窗关闭并显示新名称。换回正式库后复测键盘提交、删除和重启。
- **验证范围**　原生弹窗改造后，未签名 Debug HAP 构建、双架构库与声明校验通过。DevEco Node.js 24 测试 46/46 通过，模板 Lint 0 错误、50 条组件使用警告。此前 02.4 共享层验证已通过鸿蒙双架构测试编译、Android 主机测试 145 项和 iOS 模拟器目标 `TagStoreTest`、`db04Manage` 共 9 项，跳过 3 项云端联调。本次未更改共享层，未重跑 Android 和 iOS 测试，未在鸿蒙 API 20、真机或 x64 上运行。

### 2026-12-31 · 02.3 标签管理列表

在 HarmonyOS 26.0.1 Arm64 Mate 90 Pro 模拟器使用独立包和虚构笔记。对照 Android、iOS 的 `TagManagementScreen` 与共享预览数据，核对名称、计数、行距和空态文案。鸿蒙按 Room 查询顺序显示，重命名、删除和跳转搜索入口留到后续单元。本次未重新渲染 Android、iOS 页面。

- **列表与计数**　空库显示[创建提示](../../screenshots/v0.5/harmony-tags-empty.png)。6 条已保存笔记中有重复标签，另有 1 条模拟保存失败的笔记和 1 份草稿。主页显示 6 条、4 个标签。列表中工作 6 条、灵感 3 条、长标签 2 条、咖啡 1 条，未保存项不计入。恢复正式共享库和页面后复查[浅色](../../screenshots/v0.5/harmony-tags-light.png)与[深色](../../screenshots/v0.5/harmony-tags-dark.png)。
- **异常和返回**　临时共享库延迟并中断首次读取，检查[加载中](../../screenshots/v0.5/harmony-tags-loading.png)与[首次失败](../../screenshots/v0.5/harmony-tags-failure.png)。点击重试，收到列表后再次中断，确认[保留列表并显示横幅](../../screenshots/v0.5/harmony-tags-banner.png)，点击横幅恢复。双击入口只入栈一次，切换前后台后仍显示列表，顶栏和系统返回均可回到主页，返回时间线保留草稿。
- **验证范围**　Debug HAP、双架构动态库、声明与 Room 结构校验通过。DevEco Node.js 24 测试 36/36 通过，模板 Lint 0 错误、44 条组件建议。鸿蒙双架构测试编译通过，[游客标签订阅测试](../../../shared/shared/src/ohosTest/kotlin/com/lazynotes/shared/notes/OhosNotesTest.kt)在临时 Arm64 动态库中运行通过。共享层 Android 主机测试 144 项通过、3 项云端联调跳过，iOS 模拟器目标 `TagStoreTest` 7/7 通过。未在鸿蒙 API 20、真机或 x64 上运行。

### 2026-12-31 · 02.2 页面导航与返回

使用全新的 HarmonyOS 26.0.1 Arm64 手机模拟器和虚构笔记。沿用 02.1 三端对照结果，核对 Android、iOS 同名导航事件和统计文案。鸿蒙正式入口只展示已接入的身份与统计。

- **导航和计数**　空库从「更多」进入，显示 0 条笔记、0 个标签。3 条笔记共用 2 个标签，草稿里的新标签不计入。发送草稿后变为 4 条、3 个。恢复仓库构建后，从头像和「更多」进入均显示 [30 条、3 个](../../screenshots/v0.5/harmony-profile-light.png)。连续双击「更多」只需返回一次。删除一条带共用标签的笔记后变为 29 条、3 个。
- **返回和订阅**　长列表停在中间，从头像进入个人主页，切换前后台后按系统返回。再从「更多」进入，点击页内返回。两次返回后的控件树和列表坐标均与进入前一致。临时副本记录会话与订阅，反复进出和切换前后台时，时间线只创建一次，隐藏时退订，可见时只有一个订阅，主页出栈后关闭。
- **草稿与异常**　临时副本预填[未发送草稿](../../screenshots/v0.5/harmony-profile-return.png)，关闭自动弹起键盘，确认[编辑中的正文与高亮](../../screenshots/v0.5/harmony-edit-return.png)随页面保留。在临时共享库模拟[首次读取失败](../../screenshots/v0.5/harmony-profile-failure.png)，点击重试后在原会话[恢复统计](../../screenshots/v0.5/harmony-profile-dark.png)。未验证系统软键盘弹起时的跳转。
- **构建与测试**　未签名 Debug HAP 构建通过，双架构共享库、Room 结构和声明校验通过。DevEco Node.js 24 测试 29/29，模板 Lint 0 个错误、33 条组件使用建议。Arm64 和 x64 Kotlin 测试编译通过，[主页订阅测试](../../../shared/shared/src/ohosTest/kotlin/com/lazynotes/shared/profile/OhosProfileTest.kt)在临时 Arm64 动态库中执行通过。共享层 Android 主机测试 142 项通过，跳过 3 项 CloudBase 联调，iOS 模拟器目标编译通过。未在鸿蒙 API 20、真机或 x64 上运行。

**02.2 补充回归**

- [导航生命周期测试](../../../harmonyApp/tests/NavigationLifecycle.test.mjs)调用两个目的页绑定的回调。临时副本分别移除显示、隐藏、退订、停止时区监听或关闭会话的代码，6 次均触发对应断言。DevEco Node.js 24 测试 31/31 通过。API 26 Arm64 模拟器上两次进出主页并分别切换前后台，时间线只创建一个会话，两次主页出栈均关闭会话。
- [统计重试测试](../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/profile/ProfileStoreTest.kt)覆盖保留计数、重复点击、再次失败和恢复。共享层 Android 主机测试 143 项通过，跳过 3 项 CloudBase 联调，iOS 模拟器目标的 12 项 `ProfileStoreTest` 通过。鸿蒙独立测试包内的 Arm64 订阅测试通过。临时延迟第二次读取，确认[重试期间](../../screenshots/v0.5/harmony-profile-retrying.png)只显示「统计加载中…」，成功后恢复笔记数和标签数。

### 2026-12-31 · 02.1 游客态个人主页布局

三端使用相同的虚构数据。[浅色](../../screenshots/v0.5/profile-light.png)与[深色](../../screenshots/v0.5/profile-dark.png)均显示 3 条笔记、2 个标签。[零计数](../../screenshots/v0.5/profile-zero.png)仍显示两项统计。默认头像、「懒人」「游客 · 仅在本机记录」、菜单顺序与分组一致。各端保留系统字体、返回按钮和安全区差异。

- Android 使用 390 × 844 dp 的 Compose Preview，iOS 使用 iOS 27.0 的 iPhone 17e 模拟器，鸿蒙使用 API 26 Arm64 Mate 90 Pro 模拟器。鸿蒙独立测试包挂载了 3 个页面预览和 4 个组件预览，未打开笔记数据库。未覆盖 API 20 或真机。
- 三端对照后调整了鸿蒙系统栏背景。[复测截图](../../screenshots/v0.5/harmony-system-bars.png)取色确认，浅色和深色下两个页面的状态栏均与标题栏同色，底部手势区分别与个人主页背景、时间线输入栏同色。键盘弹起时标题位置不变，收起后输入框回到原位。
- 在临时测试入口中，依次切换完整菜单、仅标签、仅搜索和无入口。检查控件树和点击回调，确认复用的操作行触发最新回调，单行不留分隔线，无入口时只保留顶栏和身份卡片。恢复原首页入口后标题仍为「懒人笔记」。真实跳转和计数留到 02.2。
- 未签名 Debug HAP 构建通过。使用 DevEco 工程模板规则检查 ArkUI，0 个错误，新增的 7 条组件使用建议均指向独立预览。
- 补充[游客主页菜单测试](../../../harmonyApp/tests/ProfileActions.test.mjs)，覆盖 16 种入口组合、分隔线与回调替换和移除。DevEco Node.js 24 测试 26/26 通过，临时入口挂载主页编译通过。提取菜单逻辑后复查了模拟渲染，因磁盘空间不足未重跑模拟器。

## 03 账号与资料

- [ ] **03.1 注册与登录**　从个人主页进入邮箱验证注册或邮箱密码登录。游客笔记迁移由 03.4 处理，未经确认保持原归属。
  - [x] 在独立包使用模拟认证服务，验证表单校验、请求中防重复提交、失败重试、跳过资料设置与本地空间隔离。
  - [ ] 使用测试邮箱联调 CloudBase 发码、核销、注册、密码登录及账号访问核验，确认重登后可读回该账号的本地笔记。
- [ ] **03.2 昵称与头像**　从身份卡片进入个人信息，展示只读邮箱。选择、取消或更换头像，验证加载失败时的默认头像。保存与清空昵称后核对首页标题和个人主页名称。
  - [x] 在真机验证系统相册取消、示例头像的缩放与更换、模拟上传失败与重试、图片失效回退、昵称保存与清空、返回后的资料与草稿。
  - [ ] 在系统相册中选中测试图片，使用测试账号联调 CloudBase，核对头像上传、签名地址加载、昵称写入和重新登录后的资料。
- [ ] **03.3 会话与账号管理**　冷启动恢复会话。核对设置、关于、账号与安全的入口和可见性。验证改密、退出、注销二次确认与邮箱验证，清理中断后可从个人主页继续。
- [ ] **03.4 游客合并与切号隔离**　按 A01 核对目标邮箱和笔记数量，分别确认、拒绝和重复确认合并。按 A05 从账号 A 切换到 B，核对正文、标签、搜索结果、缩略图与待同步任务。04 接入同步后复验迁移数量和隔离。
  - [x] 在模拟器独立测试库使用模拟多账号服务验证 A01 确认弹窗、暂不合并保留、失败重试、非法脏数据整批回滚禁重试、确认合并后账号 70 条与游客清零，以及 A05 从账号 A 切换到 B 的正文、标签、搜索、头像/昵称与待同步队列隔离。
  - [ ] 04 接入真实同步后复验跨端迁移数量、上传去重与账号隔离。

### 2027-01-01 · 03.4 游客合并与切号隔离

在 HarmonyOS 7.0.0（API 26）Arm64 Mate 90 Pro 模拟器使用独立临时数据库与模拟多账号认证、资料服务，核对控件树、截图、数据库三空间记录与同步队列。验证后卸载临时包并重装工作区正式签名 Debug 包。

- **A01 游客合并**　游客预置 20 条笔记（含 `#work`、`#生活`），账号 `alpha@example.com`（昵称「阿木」与自定义头像）预置 50 条笔记（含 `#Work`）。登录后自动弹出居中原生弹窗[合并游客笔记？](../../screenshots/v0.5/harmony-merge-confirm-light.png)，显示目标邮箱与 20 条数量。选择「暂不合并」后，账号 A 仍为 50 条笔记、1 个标签；退出登录回到游客态仍可读回全部 20 条笔记与 2 个标签。
- **失败重试与确认合并**　重新登录 `alpha@example.com` 后切到深色并注入单次写库失败，点击「合并」显示[失败重试提示](../../screenshots/v0.5/harmony-merge-failed-dark.png)且按钮变为「重试合并」。点击「重试合并」后弹窗自动关闭，账号 A 时间线与个人主页刷新为 70 条笔记、2 个标签（`#work` 忽略大小写复用 `#Work`），库内统计 `guest=0, alpha=70(ops=21), beta=1(ops=2)`。退出登录回到游客态为空态（0 条笔记、0 个标签）。
- **非法内容整批回滚**　游客空间注入含 `U+FEFF` 的历史脏数据后重新登录点击「合并」，弹窗展示[待修正提示](../../screenshots/v0.5/harmony-merge-invalid-light.png)，「合并」按钮禁用，库内确认 `guest=2, alpha=0(ops=0)`，未产生部分提交。
- **A05 切号隔离**　退出账号 A 并登录 `beta@example.com`（无自定义昵称和头像，预置 1 条「账号B专属日程 #计划」），[账号 B 时间线](../../screenshots/v0.5/harmony-switch-account-b.png)恢复默认标题「懒人笔记」与默认头像，未弹出合并框，仅见 B 专属笔记；账号 B 个人主页（1 条笔记、1 个标签）、标签管理（仅 `#计划`）与搜索页均未出现账号 A 的正文、标签、昵称头像或待同步任务。
- **构建与测试**　正式工作区签名 Debug HAP、双架构共享库、Room 六表基线与导出声明校验通过（新增 `GuestMergeDialogState`、`observeGuestMergeDialog`、`confirmGuestMerge`、`dismissGuestMerge`）。Arm64 与 x64 的 `ohosTest` 源码编译通过（新增 `OhosNotesTest` 的 A01/A05 契约用例与 `OhosAuthTest` 合并弹窗流用例）；模拟进程动态库在 Arm64 模拟器执行 4 项 Room 合并/回滚/A05 隔离原生断言通过。DevEco Node.js 24 测试 97/97 通过（新增 `GuestMergeDialog.test.mjs` 与 `NavigationLifecycle.test.mjs` 根弹窗及 A05 切号用例）。共享层 Android 主机测试通过 156 项、跳过 3 项 CloudBase 联调，iOS 模拟器共享层主目标与测试源码编译通过。
- **待验证**　04 接入真实跨端同步后需复验合并迁移数量与跨端账号隔离；未在 API 20 或 x64 设备运行。

### 2027-01-01 · 03.2 昵称与头像

在 HUAWEI Mate 60 Pro 真机（HarmonyOS 7.0.0.130，API 26，Arm64，1260 × 2720）检查控件树、截图和返回行为。临时签名包使用独立数据库、虚构账号和模拟认证与资料服务。验证后覆盖安装工作区签名 Debug 包，未卸载或清空应用数据。

- **注册与选图**　工作区包从游客主页进入空白登录页，切到注册，取消系统选图后仍显示「选择」，输入 25 字提示「昵称最多 24 字」。临时包用项目图标代替相册原图，经过实际解码和 JPEG 编码。真机复现选图后按钮文字不变和再次选图失败，修复后[连续选择与更换](../../screenshots/v0.5/harmony-info-registration.png)正常，移除后使用「小满」注册并进入账号时间线。
- **个人信息**　点击气泡头像进入主页，再点击身份卡片。邮箱为只读文本。首次模拟上传失败时保留原头像，重试返回无效路径后[显示默认人像](../../screenshots/v0.5/harmony-info-fallback.png)，再次更换后[显示新头像](../../screenshots/v0.5/harmony-info-picked.png)。
- **保存和清空**　[保存失败](../../screenshots/v0.5/harmony-info-nickfail.png)保留输入和弹窗，改为「Mia」重试后，[个人主页](../../screenshots/v0.5/harmony-info-mia-home.png)和[时间线](../../screenshots/v0.5/harmony-info-mia-feed.png)同时显示新昵称和头像。清空后资料行显示「未设置」，[主页](../../screenshots/v0.5/harmony-info-cleared-home.png)与[时间线](../../screenshots/v0.5/harmony-info-cleared-feed.png)恢复「懒人」与「懒人笔记」。两次返回均保留草稿。
- **三端对照**　Android 390 × 844 dp Compose Preview、iOS 27.0 iPhone 17e 模拟器和鸿蒙真机均使用「小满」和 `xiaoman@example.com`。[浅色](../../screenshots/v0.5/profile-info-light.png)三行顺序与只读邮箱一致，[深色离线](../../screenshots/v0.5/profile-info-dark.png)禁用两行编辑并提示恢复网络，[头像失败](../../screenshots/v0.5/profile-info-avatar-failure.png)文案一致。返回图标、安全区和禁用态透明度随平台变化。Android 和 iOS 仅渲染页面，鸿蒙深色及离线状态由临时包提供，未修改系统设置。
- **构建与测试**　签名 Debug HAP、双架构共享库、Room 结构与声明检查、Arm64 和 x64 的 Kotlin 测试编译均通过。真机临时动态库内执行 2 项环境、2 项认证、1 项主页订阅与 1 项头像文件测试，6/6 通过。DevEco Node.js 24 测试 88/88，模板 Lint 0 错误、91 条警告。共享层 Android 主机测试通过 156 项、跳过 3 项 CloudBase 联调，iOS 模拟器账号与资料测试 78/78 通过。
- **待验证**　未读取私人相册图片，系统选图成功后的 URI 读取仍需用测试图片验证。没有真实测试账号，未发送邮件或联调 CloudBase 资料读写。未在 API 20 或 x64 设备运行。

### 2027-01-01 · 03.1 注册与登录

在 HarmonyOS 7.0.0（API 26）Arm64 Mate 90 Pro 模拟器上使用独立包和虚构数据，检查控件树与截图。正式代码通过共享层访问 CloudBase。模拟认证服务只用于临时测试包。

- **入口与表单**　未配置环境时隐藏「登录/注册」，原游客笔记仍可读。配置环境后从个人主页进入，空表单禁止提交。填写有效邮箱后可发码，键盘弹起时可滚动到提交与切换按钮，返回仍在原个人主页。
- **模拟注册**　[密码错误](../../screenshots/v0.5/harmony-auth-login-error.png)后切换到注册，保留邮箱并清空密码。发码后显示[重发倒计时](../../screenshots/v0.5/harmony-auth-register-countdown.png)。[验证码错误](../../screenshots/v0.5/harmony-auth-code-error.png)后可更正并重试。[注册中](../../screenshots/v0.5/harmony-auth-submitting.png)禁止修改输入、再次提交和切换模式，成功后直接进入账号时间线。
- **验证码回归**　[共享层测试](../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/account/AuthStoreTest.kt)按会话 ID 和验证码配对核销。重发期间禁止提交，成功后清空旧码，手动重填旧码由测试服务拒绝，改填新码后连续提交只核销一次。重发失败保留原会话、验证码和密码。
- **会话切换回归**　[共享层测试](../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/account/AccountStoreTest.kt)验证核验通过后才切换身份、续期沿用原键、退出再登录同一账号生成新键。[鸿蒙导航测试](../../../harmonyApp/tests/NavigationLifecycle.test.mjs)模拟 ArkUI 容器，验证取消登录保留草稿，切换身份释放原栈和订阅，旧页面回调不覆盖新草稿。
- **返回拦截复测**　发码时可返回个人主页。登录和注册等待访问核验时，[顶栏隐藏返回按钮](../../screenshots/v0.5/harmony-auth-back-blocked.png)，系统返回键和侧滑均停留在表单。登录核验失败后恢复返回，回到时间线仍能看到游客草稿。注册核验成功后直接进入账号时间线。
- **模拟登录与空间隔离**　[深色注册页](../../screenshots/v0.5/harmony-auth-register-dark.png)可切回登录。[服务暂时不可用](../../screenshots/v0.5/harmony-auth-login-retry-dark.png)时保留输入，重试成功。[账号个人主页](../../screenshots/v0.5/harmony-auth-profile.png)显示虚构邮箱，初始统计为零。账号搜索能找到新写入的 `account`，进程重启后游客只看到原来的 `guest`，重新登录同一模拟账号后只读回 `account`。登录凭据只在进程内保留，尚未接入游客合并和笔记同步。
- **三端对照**　使用 Android 390 × 844 dp Compose Preview、iOS 27.0 iPhone 17e 模拟器与鸿蒙模拟器，挂载虚构表单对照[登录浅色](../../screenshots/v0.5/auth-login-light.png)、[密码错误深色](../../screenshots/v0.5/auth-login-dark.png)和[注册倒计时](../../screenshots/v0.5/auth-register-light.png)。邮箱、验证码、错误提示与主操作一致。鸿蒙使用系统密码显隐图标，暂时省略可选头像和昵称区域。Android 和 iOS 仅渲染页面。
- **构建与回归**　Debug HAP、双架构动态库、Room 结构、导出声明和 Arm64／x64 Kotlin 测试编译通过。DevEco Node.js 24 测试 78/78，共享层 Android 主机测试 155 项通过、3 项 CloudBase 联调跳过，iOS 模拟器账号与主页相关测试 50/50。
- **此前的模拟器与 Lint 检查**　在模拟器临时动态库内执行 [2 项认证测试](../../../shared/shared/src/ohosTest/kotlin/com/lazynotes/shared/account/OhosAuthTest.kt)和 [1 项主页订阅测试](../../../shared/shared/src/ohosTest/kotlin/com/lazynotes/shared/profile/OhosProfileTest.kt)，并验证安装标识重复读取一致。模板 Lint 0 错误、84 条组件使用警告。
- **待验证**　未携带凭据的 HTTPS 请求收到 CloudBase 网关 HTTP 401，仅确认 TLS 和网关连通。没有可用的联调账号，未发送真实邮件、注册或登录。未在鸿蒙 API 20、真机或 x64 上运行。

## 04 文字与标签同步

- [x] **04.1 基础同步（模拟云端）**　在 Mate 90 Pro 模拟器（HarmonyOS 7.0.0.131，API 26，Arm64）使用独立 Room 数据库、模拟认证和内存推拉服务，核对控件树、截图、待发队列和游标。
  - [x] **离线保存与重试**　登录 `mia@example.com` 后模拟上传不可用。[发送「整理周报 #工作」](../../screenshots/v0.5/harmony-sync-offline-feed.png)后本机已有 1 条笔记和 1 个标签。[个人主页](../../screenshots/v0.5/harmony-sync-failed.png)显示「同步失败」和「重试同步」。点击重试后仍保留 2 条操作，标签为 `FAILED`，笔记为 `PENDING`。
  - [x] **恢复上传**　恢复模拟服务并回到前台，未再点击重试。标签与笔记上传后待发操作从 2 降至 0，增量游标推进到 2。[浅色](../../screenshots/v0.5/harmony-sync-synced-light.png)和[深色](../../screenshots/v0.5/harmony-sync-synced-dark.png)主页均显示「已同步」与「手动同步」。
  - [x] **手动增量拉取与去重**　验证包在本轮暂停前台自动请求，点击「手动同步」时由模拟云端返回新标签和笔记「周末去看海 #旅行」。游标从 2 推进到 4，[主页统计](../../screenshots/v0.5/harmony-sync-pulled-profile.png)更新为 2 条笔记、2 个标签。连续再点 3 次，游标仍为 4，队列为空，[时间线](../../screenshots/v0.5/harmony-sync-pulled-feed.png)两条笔记各出现一次。
  - **验证范围**　鸿蒙 Node.js 24 测试 100/100 通过，含默认网络恢复回调。Arm64 与 x64 的 `ohosTest` 源码编译通过。Arm64 独立测试程序链接时缺少 `aki_auto_add_v1`、`sqlite3_trace` 等符号，未执行原生测试。模拟器验证使用前台唤醒，未实测系统断网重连。验收后已清理临时数据库与验证副本，覆盖安装并启动工作区签名 Debug HAP。
  - [ ] 真实 CloudBase 环境与 Android、iOS 互换发送方，验证网络恢复自动同步、另一端增量拉取和重复拉取去重。
- [ ] **04.2 失败与冲突**　对照本地保存失败和云端同步失败的标记及重试入口。按 A02 验证临时故障恢复、被拒标签的修正与无关笔记继续上传。按 A03、A04 验证并发编辑以云端最后成功接收的版本为准，删除和编辑以两种顺序抵达时均不恢复已删笔记。

## 05 发布前验收

- [ ] 按[鸿蒙工程说明](../../../harmonyApp/README.md)核对签名安装、最低版本和双架构产物。用 DevEco 调试一次长列表滚动与搜索定位，记录设备、复现步骤和观察结果。
- [ ] 在 HarmonyOS 6.0.0（API 20）和 26.0.1 分别安装、冷启动和重启，验证本地读写、短标签收缩、长标签折行、长按菜单、编辑键盘与失败重试，记录设备和截图。
- [ ] 按 [H03、H04](../../PRD.md#07v05--鸿蒙对齐-v03) 复查各阶段截图、交互记录与未解决差异。在 API 20、26 用完整入口重跑游客和账号流程，覆盖 T01–T06、S01–S02、L01、A01–A05，以及深浅色、键盘、返回、前后台、跨日和时区变化。
- [ ] 鸿蒙分别与 Android、iOS 互换发送方，验证离线重试、增量拉取、并发编辑、删除优先与账号隔离。记录每组的发送端、接收端与最终数据。
