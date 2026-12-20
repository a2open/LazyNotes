# LazyNotes v0.1 · 第四阶段 · 双端原生首页

**状态**　待确认实施。详见[实施计划](plan.md)与[开发任务](tasks.md)。前三阶段已完成共享存储（Room v1）与 `TimelineStore` 双端验证（详见 [第三阶段验收](../03-timeline-store/tasks.md)）。

**依据**　[PRD T01–T06](../../../PRD.md) · [产品决策](../../../product-decisions.md) · [版本规划](../../../roadmap.md) · [v0.1 架构](../../../architecture/v0.1.md) · [交互原型](../../../LazyNotes.html)

## 问题陈述

共享层 `TimelineStore` 与 Room 仓储已通过 Android 真机和 iOS 模拟器测试，但两个原生入口目前仍展示虚构的 `TimelinePreview` 快照。需要以 Compose 和 SwiftUI 分别接入真实 `TimelineStore`，完成 v0.1「本地文字」的完整用户路径，并在两端保持一致的规则、文案与深浅色视觉表现。

## 解决方案

- **Android（`androidApp/`）**：以 `TimelineViewModel` 持有 `TimelineStore`，`TimelineRoute` 按生命周期收集 `store.state`，`TimelineScreen` 纯粹渲染不可变 `TimelineState` 并回调用户操作。
- **iOS（`iosApp/`）**：以 `@MainActor` `TimelineViewModel`（`@Observable`）持有 `TimelineStore`，用 `store.state.value` 初始化 `private(set) var state`，在 `Task` 中通过 Swift Export 导出的 `store.state.asAsyncSequence()` 收集更新，并在视图离开时取消 `Task`，模型销毁时关闭 `Store`。
- 不改动 `shared/shared/schemas`（schema v1），不引入 v0.2 及以后版本的未上线入口。

## 范围与隐藏项

- **包含**：PRD T01–T06 全部本地文字交互、跟随系统深浅色、软键盘与安全区域适配、回到前台/时区变化刷新时间标签。
- **不包含（入口隐藏）**：头像跳转个人主页、搜索、更多（聊天信息）、标签解析与展示、`+` 附件面板、图片/拍照、语音/表情按钮、草稿持久化（禁止使用 `SavedStateHandle` / `rememberSaveable` / `SceneStorage`）、「已编辑」标识。
- 保留 `LazyNotesApp.swift` 中 `#if DEBUG` 的 `-checkTimelineStore` 验证入口，便于回归 Swift Export。

## 行为与文案契约

| 编号 | 界面/交互 | 固定文案与约束 |
| --- | --- | --- |
| T01 | 顶栏与空态/异常态 | 顶栏仅居中显示 `state.title`（「懒人笔记」）；加载中显示轻量进度指示；读取失败（`ReadFailed`）显示「加载失败，点击重试」及重试按钮，**不显示空态**；仅 `state.isEmpty` 时居中显示「记录此刻的想法」与「像给自己发消息一样，随手记下生活。」 |
| T02 | 输入栏与发送 | 多行输入，回车换行，不提供语音/表情/`+` 按钮；纯空白不可发送；`input.isNotBlank()` 时显示/高亮「发送」；发送后立即清空输入并显示气泡，超过 300ms 显示进度。新增失败在气泡左侧显示红色重试图标，长按可复制、重试或删除。读取失败或重读期间，已保存和新增失败的气泡仍可长按，菜单仅提供复制。编辑失败保留输入并提示「保存失败，请重试」 |
| T03 | 时间线气泡与时间头 | 从旧到新排列，灰色背景 + 右侧绿色圆角气泡 + 右侧方形圆角默认头像（无点击事件）；时间头居中弱化展示 `NoteRow.timeLabel`（为 `null` 则不渲染）；首屏与发送时按 `scrollTargetId` 滚动到底部目标后调用 `acknowledgeScroll(id)`；编辑不触发滚底 |
| T04 | 长按悬浮菜单与复制 | 长按气泡弹出深灰色（`#414141`）悬浮菜单，含「复制」（全文复制，不含时间与头像）、「编辑」、「删除」；点击空白处或页面滚动时收起 |
| T05 | 原位编辑 | 点击「编辑」且已有其他草稿时，弹出确认框：「当前输入的内容将丢失，是否继续编辑？」（按钮：「取消」/「继续编辑」）；进入编辑后原气泡描边高亮（`#08B368`），底栏显示「正在编辑」「取消」并把发送按钮切换为「保存」；目标在提交时返回 `MissingNote` 则提示「笔记已不存在」并清空草稿与编辑态 |
| T06 | 删除确认与重启 | 点击「删除」弹出确认框，含「删除后无法恢复」（按钮：「取消」/「删除」）；取消不写库，确认后调用 `store.confirm()`；进程重启后仅保留已提交笔记，未发送或未保存内容消失 |

## 视觉规范（对齐 `LazyNotes.html`）

| Token | 浅色 | 深色 |
| --- | --- | --- |
| 页面背景 | `#EDEDED` | `#111111` |
| 顶栏/底栏 | `#F7F7F7` | `#1C1C1C` |
| 输入框/弹窗表面 | `#FFFFFF` | `#232323` |
| 主文字 / 弱化文字 | `#181818` / `#777777` | `#EEEEEE` / `#AAAAAA` |
| 笔记气泡（正文 `#111111`） | `#95EC69` | `#36A65E` |
| 主按钮 / 编辑高亮 | `#07B660` / `#08B368` | `#07B660` / `#08B368` |
| 默认头像底色 | `#F7CD77` | `#F7CD77` |
| 长按菜单底色（文字 `#FFFFFF`） | `#414141` | `#414141` |
| 错误/危险操作 | `#E84444` | `#E84444` |

## 平台生命周期与输入法约束

- **Android**：
  - `TimelineViewModel` 持有 `createTimelineStore(application, viewModelScope, replaceDraft)`，`onCleared()` 显式调用 `store.close()`。
  - `TimelineRoute` 使用 `collectAsStateWithLifecycle()` 收集 `store.state`；在 `ON_RESUME` 与系统时区变化（`ACTION_TIMEZONE_CHANGED`）时调用 `store.refreshTime()`。
  - 根布局适配 `enableEdgeToEdge()`、`safeDrawingPadding` / `imePadding`，中文拼音组合输入（composition）期间不重置或格式化输入框文本。
- **iOS**：
  - `TimelineRoute` 首次显示时创建并用 `@State` 持有 `@MainActor` `TimelineViewModel`。
  - `onAppear` / `scenePhase == .active` 时启动或恢复 `Task` 收集 `store.state.asAsyncSequence()`（避免重复订阅）并调用 `store.refreshTime()`；监听 `NSSystemTimeZoneDidChange` 调用 `store.refreshTime()`；`onDisappear` 取消 `Task`；模型销毁时关闭 `Store`（`deinit` 或显式清理，确保取消 `Task` 并调用 `store.close()`，因 `StateFlow` 不会随 `close()` 自动结束）。
  - 注意 Swift 6 严格并发：`TimelineViewModel` 隔离在 `@MainActor`，弱捕获 `[weak self]`。

## 验收场景（对应 PRD T01–T06）

1. **首次冷启动（T01）**：无样例数据、无未实现按钮，标题「懒人笔记」，显示空态引导文案。
2. **离线连发与多行文本（T02）**：飞行模式下连续发送含换行/缩进/`#词` 的两条笔记，纯空白无法发送；杀进程重启后两条笔记均保留。
3. **时间分组（T03）**：连续发送两条间隔 ≤ 5 分钟不重复显示时间；跨日/跨时区或删掉中间笔记后时间标签自动更新。
4. **长按菜单与复制（T04）**：长按弹深灰菜单；「复制」剪贴板仅含正文不含时间/头像；点空白收起。
5. **原位编辑与丢弃确认（T05）**：输入框有草稿时点「编辑」弹丢弃确认；拒绝保留草稿；继续后气泡高亮、底栏显示「正在编辑/取消/保存」；取消不恢复此前丢弃内容；保存后顺序与创建时间不变、不滚底、无「已编辑」标识。
6. **永久删除与无草稿（T06）**：删除确认含「删除后无法恢复」；取消保留；确认后永久删除，最后一条删除后回到空态；未发送文字和未保存修改杀进程重启后消失。
7. **系统深浅色与软键盘**：浅色/深色切换正常可读，软键盘弹出时输入栏不被遮挡，中文输入法拼音候选正常上屏。点击发送后保持键盘原有状态，写入期间键盘不会先收起再弹出，可直接输入下一条，失败后保留气泡且不回填原文。用户主动收起键盘后不强制弹出。
