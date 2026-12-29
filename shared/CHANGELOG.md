# LazyNotesShared 变更记录

## v0.5 开发中

- 三端共用 [composerFeedback](API.md#v05-时间线输入反馈) 计算输入栏按钮状态、计数与校验提示。
- 鸿蒙直接导出 `TimelineStore`，移除会话代理。会话创建时固定游客空间，仓储在 `Dispatchers.IO` 上取得进程数据库。Room 结构保持不变。
- 鸿蒙直接调用 `refreshTime()`，供页面恢复和前台时区变化时调用。重试订阅时不再重算时间标签。
- 鸿蒙 `createTimelineStore(dir, replaceDraft)` 构造时接收 `replaceDraft: (text: string) => void`，页面隐藏期间仍同步交付草稿替换事件。移除 `awaitChange()`、`read()` 和 `TimelineUpdate.draft`。
- `observeTimeline(store: TimelineStore, observer: (state: TimelineState) => void): FlowSubscription` 通过 `observer(state: TimelineState)` 直接推送共享快照。每次调用独立收集，ArkTS 宿主需保存句柄并调用 `cancel()` 退订。会话关闭时取消所有剩余订阅。
- 移除鸿蒙的 `TimelineUpdate` 和 `TimelineRow`。ArkTS 与 iOS 共用 `sharesRowsWith`，只在订阅首帧和列表引用变化时读取完整数组。
- 鸿蒙游客时间线改用 [TimelineStore 会话接口](API.md#v05-鸿蒙游客时间线)。移除 v0.4 验证页专用的标题和单次读写导出。游客数据库路径和 Room 六表 v1 保持不变。

## v0.4 开发中

- 标准 KMP 和 OHOS 分开加载版本目录。Android SDK 快照改为 `catalog/<sharedSdk>/sdk.versions.toml`，仅交付共享库坐标与版本。该发布机制后续已移除。

## v0.3.0 候选版（未发布）

- 对齐正文、标签与云函数输入校验，拒绝含 U+FEFF 的标签和无有效正文的提交。游客合并校验失败时整笔回滚，双端提示修正。Room 六表 v1 保持不变。
- 支持账号登录、游客数据合并、文字与标签同步、冲突处理及手动重试。单条正文最多 1,000 字，标签最多 9 个。
- 新增 `AccountStore.requestNoteSync()`。活跃会话中，时间线重试与游客合并成功只唤醒笔记和标签推拉。个人主页手动同步、回到前台和网络恢复仍通过 `requestSync()` 刷新资料。
- Android 默认使用共享源码，独立消费 Maven 制品时可指定随包发布的版本目录快照。Coil 降到 3.6.3，应用与共享库运行时均使用 Kotlin 2.4.21。
- iOS 通过 SKIE 0.10.17 生成静态框架，沿用 `LazyNotesShared` 模块名。Swift 侧直接用 `for await` 订阅共享状态。
- Android 和共享层统一使用 Gradle 9.7.0、AGP 9.3.1 和 Kotlin 插件 2.4.21。Room 3.0.2 沿用原六表 v1，无需迁移数据。
- 冻结六表 Room v1 迁移基线，关闭破坏性重建。旧开发库不自动迁移，缺少迁移路径或结构校验失败时保留原库。

## 未发布

- **注册、登录与游客笔记确认合并**：扩展 CloudBase 认证协议（邮箱验证码发送/校验与无用户名注册），新增页面级 `AuthStore` / `AuthState` / `AuthMode` / `AuthFailureReason` / `AuthInputRules` / `AuthPreviewFixtures`；`AccountStore` 新增 `isConfigured`、`guestMergeDialog`、`confirmGuestMerge()`、`dismissGuestMerge()`，并在应用级作用域内完成注册后初始昵称/头像发布与游客笔记合并确认检查。`AndroidProfile` 与 `IosProfile` 接通 `clearAccountNotes` 清理本地账号空间。
- 时间线、标签与检索工厂支持按账号空间创建。新增 `AccountState.sessionKey` 和 `NoteRow.syncFailed`，同步进度绑定会话代次。个人主页支持查看上传或拉取失败并手动重试。

- 为 `notes`、`tags`、`note_tags` 增加 `space_id` 复合约束与外键，按游客和账号 UID 隔离数据。增加 `local_rev` 修订号与 `sync_operations`、`sync_tombstones`、`sync_cursors` 三张同步表。账号写入在同一 SQLite 写事务内登记待同步操作与删除标记，游客仅写本地。
- 区分退出登录与注销账号流程：退出登录明示保留云端与本机未同步数据，支持安全存储锁定重试；注销账号支持独立影响说明、邮箱二次验证（覆盖错误/过期与取消）、服务端清理中断断点续跑（先冻结再清业务与头像最后删身份）及本机清理中断后的同进程重试。应用级协调器在页面关闭后继续执行已确认的操作，重试仅处理未完成的本机步骤。重启后会话核验可清理失效凭据。
- 移除 `TimelineState.title`，首页标题由账号状态与共享默认标题提供。
- 个人主页的身份字段和空间统计分别归入 `ProfileState.identity` 和 `ProfileState.stats`，编辑昵称草稿时复用两份快照。
- 新增个人主页状态机 `profile.ProfileStore`、空间统计订阅（笔记数/标签数）、昵称规范化与展示标题规则（`ProfileInputRules`）及 `ProfilePreviewFixtures`。保存昵称和替换头像成功后统一按会话代次发布，昵称与头像各自更新对应字段，替换失败保留会话中的最新头像，账号切换忽略旧会话迟到写响应。
- 新增应用级会话管理。Ktor 处理 CloudBase 邮箱密码登录、刷新与账号核验。Android Keystore 和 iOS Keychain 分环境保护恢复凭据，损坏凭据自动清理回退游客态。游客路径不创建网络客户端。
- 当前账号核验遭拒时立即停用会话。登录可打断在途自动刷新，退出串行清理安全存储。

- 搜索关键词防抖 250 毫秒。查询和重置期间保留上次结果或空态，收到新结果后一次替换。刷新失败时提示重试，旧笔记仍可浏览。

- 共享输入校验按 Unicode 17 扩展字素簇限制正文 1,000 字，按已有比较键限制每条 9 个标签。新建先提取标签，编辑保留字面量。历史数据不迁移、不截断。
- [属性表生成器](tools/graphemes.mjs)读取 [Unicode 17 UCD](https://www.unicode.org/Public/17.0.0/ucd/) 的 `auxiliary/GraphemeBreakProperty.txt`、`emoji/emoji-data.txt` 和 `DerivedCoreProperties.txt`。从 shared 运行 `node tools/graphemes.mjs <UCD目录>` 可重新生成。数据遵循 [Unicode 许可](UNICODE-LICENSE.txt)。

## 0.2.0 · 2026-12-21

- 共享库版本升级至 `0.2.0`，Android 通过 Composite Build 引用本地模块，iOS 继续通过 Swift Export 源码导出 `LazyNotesShared`。
- **Room 迁移（v1 → v2）**：新增 `tags`、`note_tags` 表及索引，支持从 v1 自动升级，旧笔记正文原样保留且初始未分类；无降级迁移。见 [存储验证记录](../docs/specs/v0.2/02-local-storage/tasks.md)。
- **标签解析与整理状态**：
  - 时间线新建提交自动提取空白分隔的 `#标签`（忽略大小写去重，保留 `C#` 等字面文本），失败重试沿用原解析结果；编辑正文不解析也不改动标签。
  - 新增 `NoteTagEditorStore`（按 `noteId` 创建）、`TagManagementStore`（支持 `confirmRename` / `confirmDelete`、`dialog` 状态与 `canConfirm`）与 `SearchStore`（关键词、本地日期区间、多标签交集、未分类互斥）。
  - 新增 `NoteRow.canEditTags` 与 `TagInputRules.hasNoteBody(input)`，并补充 `TimelinePreviewFixtures.highlighted()`、`TagPreviewFixtures`、`SearchPreviewFixtures`。
- **通用视图状态与交互简化**：
  - 根包新增 `ViewState`（`Loading`、`Failure`、`Empty`、`Success`），四个页面状态统一提供派生属性 `viewState`，列表页提供 `showReadErrorBanner` 与 `isEmpty`。
  - **调用方变更**：首页 `requestDelete(id)` 调整为直接删除（失败气泡仅从内存移除），`Confirmation` 仅保留放弃草稿确认；滚动定位采用 `ScrollRequest(id, mode: ScrollMode)` 与 `readyScrollRequest`，回执方法签名为 `acknowledgeScroll(id: String)`。见 [公开接口基线](API.md)。

## 0.1.0 · 基准提交 3cfc9ef

提供本地文字笔记、共享时间线状态、乐观发送、失败重试及双端预览。
