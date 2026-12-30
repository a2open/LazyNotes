# LazyNotesShared 公开 API 基线

基准为 `3cfc9ef`（0.1.0）。下文已定稿至 **0.2.0** 归档版本。Android 直接使用[库模块](shared/build.gradle.kts)源码。以下手工清单覆盖公开业务接口，排除内部构造器、Room 类型与编译器合成成员。

## v0.5 时间线输入反馈

[composerFeedback](shared/src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineFeedback.kt) 接收正文 `text` 和编辑标志 `editing`，调用 `TagInputRules.validate`，返回 `ComposerFeedback`。Android 直接调用，Swift 使用 `TimelineFeedbackKt.composerFeedback(text:editing:)`，鸿蒙通过 `libkn.so` 直接调用导出的 `composerFeedback(text, editing)`。

Android 和 iOS 的 `TimelineViewModel` 持有独立的 `TimelineDraft`，仅输入区按当前编辑模式读取反馈。Android 使用派生状态，iOS 在正文写入时清除缓存。普通键入不更新页面状态，提交时仍由 Store 校验。

- `showSubmit` 决定是否显示发送或保存按钮。`canSubmit` 只判断内容，页面还要检查写入权限。
- `tagsOnly` 提示补充正文。`counter` 为可空的计数或纠错文案，`warning` 决定是否突出提示。编辑时井号按正文处理。

## v0.5 鸿蒙游客时间线

仅在 [ohosShared](../ohosShared/README.md) 构建中，[OhosTimeline](shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt) 通过 `libkn.so` 导出以下接口。每个页面在 ArkUI 主线程创建和使用一个会话。AKInterop 以 `compact` 模式生成 ArkTS 声明，宿主和共享库需一起更新。

- `createTimelineStore(dir, replaceDraft)` 用应用持久目录和 `replaceDraft: (text: string) => void` 创建会话，数据空间固定为游客。每个页面独占返回的 `TimelineStore`，共用进程数据库。默认导出公开成员，通过 `@KNHide` 排除 `state`、`snapshot` 和 `locateNote`。
  - `replaceDraft(text: string): void` 在主线程同步替换输入，空串表示清空。Store 先更新状态快照再替换草稿，重选同一条笔记时可能只收到草稿回调。
  - 草稿回调持续到会话关闭。页面隐藏期间保存成功会立即清空对应的编辑草稿，恢复订阅时不重放。只有前台回填非空白的编辑正文时才请求焦点。
- `refreshTime()` 按当前时区重算时间标签并重新安排午夜刷新。新会话已初始化日历，恢复已有会话时在订阅前调用，前台时区变化时直接调用。单独调用 `observeTimeline` 不会刷新时间。
- `observeTimeline(store: TimelineStore, observer: (state: TimelineState) => void): FlowSubscription` 每次创建独立的状态订阅。同一会话可同时订阅多次。主线程可能在 `observeTimeline` 或同步操作返回前收到状态。
  - 调用方持有返回的[订阅句柄](shared/src/ohosMain/kotlin/com/lazynotes/shared/platform/FlowSubscription.kt)。`cancel(): void` 只取消本次订阅，可重复调用。页面隐藏时取消，恢复时重新订阅。若首帧回调期间已退出或重新订阅，收到旧句柄后立即取消它。
  - `observer(state: TimelineState): void` 直接交付 [Store 的只读快照](shared/src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineState.kt)。`state.rows` 始终是完整的 `NoteRow[]`，标签为 `NoteTag[]`，保存状态和错误分别用 `saveStatus.name` 和 `error?.name` 读取。
  - 每次订阅首次读取完整列表。后续先调用 `state.sharesRowsWith(previous)`，返回 `true` 时跳过 `state.rows` 的跨语言读取。空数组清空列表。
  - 桥接失败时保留原列表和草稿，重试时先取消原订阅，再重新订阅获取完整列表，不重放写入。
- 直接调用 `TimelineStore` 的方法，包括 `submit(text)`、`requestEdit(id, hasDraft)`、`cancelEdit()`、`requestDelete(id)`、`confirm()`、`dismiss()`、`retrySave(id)`、`retryRead()` 和 `acknowledgeScroll(id)`。
- 页面销毁时调用 `close()`，停止所有订阅和草稿回调，可重复关闭。关闭后调用 `observeTimeline` 返回可安全取消的空句柄。

## v0.4 SDK 分发与鸿蒙验证接口

v0.4 曾支持 Android SDK 版本快照。当前 Android 仅使用源码，构建方式见 [Android 工程说明](../androidApp/README.md)。

以下三条鸿蒙专用函数仅用于 v0.4 技术验证，v0.5 已随验证页移除。正式时间线使用上方的会话接口，沿用原游客数据库。Android 与 iOS 的接口及制品版本不变。

- `previewTitle(): string` 同步返回共享预览标题。
- `saveGuestNote(filesDir: string, input: string): Promise<string>` 接受应用持久目录和未裁剪的原文。校验不通过返回空串，游客事务提交后返回 ID。
- `readGuestNotes(filesDir: string): Promise<string>` 读取一次游客时间线，按创建顺序返回只含 `id` 和 `body` 的 JSON 数组字符串。空库返回 `[]`。两条异步接口在 IO 线程访问数据库，调用方分别处理写失败和读失败。

## 0.3.0 候选基线

基于 `eaf243c` 的业务接口与 Room v1。下列 v0.3 增量叠加在 v0.2 归档上。阶段 05 改变构建和分发，未新增公开业务接口。Android 坐标为 `com.lazynotes:shared:0.3.0`。Swift 包产品 `LazyNotesSharedLibrary` 导出的模块仍为 `LazyNotesShared`。详见[验证记录](../docs/specs/v0.3/05-release/tasks.md)。

05.A 基于 `c5f3a83` 迁移构建工具链，公开业务接口及六表 v1 未变。拆分前的独立 Android 工程使用 Maven 仓库中的 `catalog/<sharedSdk>/lazynotes.versions.toml` 快照，通过 `-PversionCatalog` 指定绝对路径。05.B 使用 SKIE 0.10.17 生成静态框架，保留模块名。

## v0.3 冷启动导航增量（未发布）

- `AccountStore.isSessionReady` 同步读取本机恢复是否结束。双端导航订阅 `AccountStore.navigation`，从同一个 `SessionNavigationState` 读取 `isSessionReady` 和 `sessionKey`。就绪前只显示背景，就绪后按代次创建导航。空代次进入游客空间，账号代次在网络验证前即可读取本地数据。
- 无配置时直接就绪。安全存储暂时锁定时保留凭据，结束占位，沿用原有重试机制。后续网络刷新不重置就绪状态。

## v0.3 账号安全增量（未发布）

- 在主线程调用 `AccountStore.createChangePassword()` 创建弹窗独占的 `ChangePasswordStore`。观察 `state` 中的 `busy`、`sent`、`completed` 和 `message`，调用 `sendCode()`、`submit(old, password, confirmation, code)`，离页时 `close()`。敏感输入由原生弹窗临时持有，不写入共享状态。
- 注销沿用 ProfileStore 原接口。发码与确认均通过已认证的 deleteAccountData 事件函数完成，只有 COMPLETED 才进入本地清理。冻结后允许当前会话在令牌有效期内续跑，服务器定时任务独立补偿。

## v0.3 注册登录与游客合并确认增量（未发布）

- `account.AccountStore` 新增 `isConfigured: Boolean`、`guestMergeDialog: StateFlow<GuestMergeDialogState?>`、`confirmGuestMerge()` 与 `dismissGuestMerge()`。仅当 `isConfigured` 为真时开放注册/登录入口；交互式登录或注册激活会话后在应用级作用域检查待迁入游客笔记并发布 `GuestMergeDialogState`（`email`、`noteCount`、`merging`、`failed`、`canDismiss`）。
- 新增 `account.AuthMode`（`Login`、`Register`）、`account.AuthFailureReason`（`InvalidEmail`、`InvalidCredentials`、`EmailAlreadyRegistered`、`InvalidVerificationCode`、`VerificationExpired`、`WeakPassword`、`RateLimited`、`AccountRejected`、`StorageError`、`ServiceUnavailable`）、`account.AuthInputRules`（`PASSWORD_MIN_LENGTH`、`PASSWORD_MAX_LENGTH`、`normalizeEmail`、`isValidEmail`、`isValidVerificationCode`、`isRegistrationPasswordValid`）、`account.AuthState`、`account.AuthStore` 与 `account.AuthPreviewFixtures`。
- `AuthStore` 工厂：Android 使用 `createAuthStore(context, parent, accountStore, initialMode = AuthMode.Login)`；iOS 使用 `IosAccount.shared.createAuth(accountStore:initialMode:)`。页面关闭时调用 `close()` 以取消倒计时并清理未提交的本地临时头像缩略图。
- `profile.ProfilePreviewFixtures` 新增 `reauthenticationRequired()`。

## v0.3 阶段 04 增量（未发布）

- `account.GuestMergeDialogState.needsCorrection` 表示游客笔记需要修正。此时 `failed` 为真、`canConfirm` 为假，提示暂不合并，退出账号修正后重新登录。临时写入失败仍可重试。`AuthPreviewFixtures.guestMergeInvalidInput()` 提供相应预览。
- `AccountState.sessionKey` 标识本次会话。登录、退出或同账号重新登录时重新创建导航及页面作用域。更新资料和令牌续期保留页面。
- 创建时间线、检索和标签 Store 时传入当前 `AccountState?`，空值选择游客空间。Android 的 `createTimelineStore` 在 `replaceDraft` 前新增默认值为 null 的 `account`，其余三个工厂在末尾新增该参数。Swift 使用 `IosTimeline.shared.create(account:replaceDraft:)`、`IosSearch.shared.create(initialTagId:account:)`、`IosTags.shared.createEditor(noteId:account:)` 和 `IosTags.shared.createManagement(account:)`。
- `NoteRow.syncFailed` 表示已保存笔记上传失败或关联标签被永久拒绝。红色感叹号调用 `AccountStore.requestNoteSync()`，本地保存失败仍由 `TimelineStore.retrySave(id)` 处理。无关的待发项和拉取失败不标记具体笔记。
- `ProfileSyncStatus.Failed` 表示暂时失败，`ContentRejected` 提示检查标签或正文，`Conflict` 提示操作 ID 冲突。手动同步不会重发已隔离版本。修改后由新操作上传，确认后清理同一对象更早的拒绝记录。
- 主线程调用 `AccountStore.requestNoteSync()` 唤醒笔记和标签推拉，活跃会话不额外读取资料。游客合并成功后自动调用。弹窗的 `noteCount` 为预览值，确认时迁入事务读取的全部游客笔记。
- 网络恢复、回到前台和个人主页手动同步（`ProfileStore.requestManualSync()`）通过主线程的 `AccountStore.requestSync()` 同时刷新账号资料。两个入口共用推拉任务，连续唤醒会合并。先发送本地操作，再逐页拉取，空队列也会拉取。待核验或冷启动存储锁定后先恢复认证，激活时回读资料。游客和需要重新登录的账号不会启动同步。

## v0.3 阶段 02 增量（未发布）

- 移除 `timeline.TimelineState.title`。双端首页使用 `AccountState.timelineTitle`，游客和无账号预览使用 `profile.DEFAULT_TIMELINE_TITLE`。
- Android 用 `createAccountStore(context, parent, environment)`，iOS 用 `IosAccount.shared.create(environment:)`。Android 省略环境参数、iOS 调用 `createDevelopmentStore()` 时使用构建时的本地开发配置。空环境保持游客模式。
- 每个应用进程在主线程创建一个 `account.AccountStore`，构造时异步恢复。通过 `isConfigured`、`state` 和 `guestMergeDialog` 观察账号配置、会话和合并提示。同步入口见阶段 04。交互式登录/注册由 `AuthStore` 驱动，已激活登录态须先退出回到游客后再登录其他账号。`refresh()`、`signOut()`、`operation` 与 `AccountOperation` 限共享层内部使用，单独调用 `AccountStore.close()` 不会退出账号。
- `state` 发布可空的 `AccountState`，包含 `userId`、`nickname`、`email`、`avatarUrl`、`access` 及派生名称 `timelineTitle`、`displayName`。空值表示无当前账号，`Pending` 表示等待验证，只有 `Active` 可进入同步，`ReauthenticationRequired` 必须重新登录。Swift 层不接收访问令牌或刷新令牌。冷启动核验通过后从 `checkAccountAccess` 恢复展示邮箱，旧版响应未提供邮箱时保持空值。邮箱不写入恢复凭据。
- 本地凭据损坏或解密失效会自动清理并回退为游客态；恢复联网或设备解锁后由 `requestSync()` 触发认证恢复。
- 当前 UID 经续期或同步核验明确拒绝时，停止续期、要求重新登录并清理凭据；登录态下拒绝直接发起新账号交互式登录。
- 新增 `profile` 子包：Android 用 `createProfileStore(context, parent, accountStore, onRequestSync)`，iOS 用 `IosProfile.shared.create(accountStore:observeStats:observeExitDialogs:onRequestSync:)`。`ProfileStore` 订阅当前空间笔记与标签统计并同步会话资料，提供 `openNicknameEditor()`、`updateNicknameDraft(input)`、`dismissNicknameEditor()`、`saveNickname()`、`replaceAvatar(sourcePath)`、`requestManualSync()`、`retryStats()`、`dismissError()`、`requestSignOut()`、`dismissSignOutDialog()`、`confirmSignOut()`、`requestDeleteAccount()`、`dismissDeleteAccountDialog()`、`sendDeleteCode()`、`updateDeleteCode(input)`、`confirmDeleteAccount()`、`close()`。`SignOutDialogState`、`DeleteAccountDialogState`、`DeleteAccountStep`、`DeleteAccountError` 区分退出登录与注销账号二次确认和断点重试，`ProfileInputRules` 统一昵称规范化与首页/个人主页标题规则，`ProfilePreviewFixtures` 提供游客、已登录默认昵称、自定义昵称、失败态及退出/注销虚构状态。
- `AccountStore` 持有已确认的退出与注销操作，关闭个人主页不会取消清理。`DeleteAccountDialogState.cleanupStarted` 表示已进入不可撤销阶段，此时关闭弹层会设置 `ProfileState.deletionPostponed`。同进程内再次调用 `requestDeleteAccount()` 恢复原清理阶段，无需重新发码。
- `ProfileState.identity`（`ProfileIdentity`）提供登录状态、邮箱、已保存的自定义昵称和头像路径，派生 `displayName`、`subtitle`、`nicknameSummary` 与 `timelineTitle`。`ProfileState.stats`（`ProfileStats`）提供 `noteCount`、`tagCount`、`loading` 和 `readFailed`。双端顶卡直接接收这两份快照和重试回调，编辑草稿及提交进度留在页面状态。

## v0.3 阶段 01 增量（未发布）

- `search.SearchResult` 与 `timeline.NoteTag` 按值比较。结果包含笔记 ID、正文、创建时间及有序标签，标签包含可空 ID 与名称。构造器和 `copy` 仅共享层内部可用。
- `tags.TagInputRules.validate(input: String, editing: Boolean): NoteInputStatus` 返回 `bodyCount`、`bodyLimit`、`excess`、`tagCount`、`tagLimit`、`hasBody`、`tooManyTags` 和 `canSubmit`。04.6a 新增 `hasInvalidTag`（异常标签）和 `hasInvisibleBody`（正文只含空白和 U+FEFF，且含 U+FEFF），均阻止提交并保留输入。编辑只校验字面正文，标签数量由独立面板校验。`hasNoteBody` 仍只判断是否有有效正文。新增字段待 Xcode 补验。
- `tags.NoteTagEditorState` 增加 `tagLimit` 和 `tooManyTags`。超限时可以移除标签，保存不触发写入。`tags.TagPreviewFixtures.editorOverLimit()` 提供虚构超限选择。
- Swift 调用 `TagInputRules.shared.validate(input:editing:)`。以下为 v0.2.0 归档基线。

## Kotlin

根包 `com.lazynotes.shared` 中，`TimelinePreview.snapshot(): TimelineSnapshot` 返回只读的 `title: String`、`noteId: String`、`text: String`；`ViewState`（`Loading`、`Failure`、`Empty`、`Success`）供双端通用多状态布局复用。时间线接口位于子包 `timeline`。

```kotlin
// androidMain
fun createTimelineStore(context: Context, parent: CoroutineScope, replaceDraft: (String) -> Unit): TimelineStore
// iosMain
IosTimeline.create(replaceDraft: (String) -> Unit): TimelineStore

// TimelineStore，以下操作均返回 Unit
val state: StateFlow<TimelineState>
val snapshot: TimelineState
fun submit(text: String)
fun retrySave(id: String)
fun requestEdit(id: String, hasDraft: Boolean)
fun cancelEdit()
fun requestDelete(id: String) // 首页直接删除，失败气泡只从内存移除
fun confirm() // 放弃输入并切换编辑
fun dismiss()
fun retryRead()
fun locateNote(id: String)
fun acknowledgeScroll(id: String)
fun refreshTime()
fun close()
```

| 只读类型 | 字段或方法 |
| --- | --- |
| TimelineState | rows: List<NoteRow>、loading: Boolean、editingId: String?、writing: Boolean、confirmation: Confirmation?、scrollRequest: ScrollRequest?、readyScrollRequest: ScrollRequest?、highlightedId: String?、error: TimelineError?、title: String、canWrite: Boolean、isEmpty: Boolean、viewState: ViewState、showReadErrorBanner: Boolean、sharesRowsWith(previous: TimelineState): Boolean |
| NoteRow | id: String、body: String、createdAtMs: Long、timeLabel: String?、saveStatus: SaveStatus、canShowMenu: Boolean、canEditTags: Boolean、tags: List<NoteTag> |
| NoteTag | id: String?、name: String。临时标签 ID 为空 |
| ScrollMode | Tail、Locate |
| ScrollRequest | id: String、mode: ScrollMode |
| Confirmation | id: String，放弃当前输入后要编辑的笔记 ID |
| SaveStatus | Pending、Saving、Saved、Failed |
| TimelineError | ReadFailed、WriteFailed、MissingNote |
| TimelinePreviewFixtures | empty()、populated()、savingAndFailed()、editing()、highlighted()、readFailed()、discardConfirmation() 均返回 TimelineState |

## 整理与检索（0.2.0）

Android 工厂接收 Context 和父 CoroutineScope，返回值与下表同名。iOS 入口位于相应子包。三个 Store 均提供只读 `state: StateFlow<对应状态>`、`retryRead()` 和 `close()`。页面在主线程创建并发送事件，无返回值操作在 Kotlin 为 Unit。

| 包与状态 | Android 工厂 | Swift 入口（已核对生成签名） |
| --- | --- | --- |
| tags / NoteTagEditorState | createNoteTagEditorStore(context, parent, noteId: String) | IosTags.shared.createEditor(noteId:account:) |
| tags / TagManagementState | createTagManagementStore(context, parent) | IosTags.shared.createManagement(account:) |
| search / SearchState | createSearchStore(context, parent, initialTagId: String? = null) | IosSearch.shared.create(initialTagId:account:) |

- 按 `noteId` 打开编辑器，Store 会读取该笔记当前的标签（笔记不存在置 `MissingNote`，不标 `readFailed`）；从首页唤起时仍先检查 `canEditTags`。NoteTagEditorStore 提供 toggleTag(id: String)、addTag(name: String): Boolean、removeNewTag(name: String)、save()。状态包含 selectedTags: List<NoteTag>、availableTags: List<TagItem>、saved: Boolean、viewState: ViewState（加载、读错、正常，无 Empty）。关闭即丢弃未提交选择。
- TagManagementStore 提供 requestRename(id: String)、updateName(name: String)、requestDelete(id: String)、dismiss()、confirmRename()、confirmDelete()。状态包含 tags: List<TagItem>、dialog: TagManagementDialog?（kind: TagDialogKind、tag: TagItem、renameInput: String）、canConfirm: Boolean、isEmpty: Boolean、viewState: ViewState、showReadErrorBanner: Boolean。读取失败、加载中或写入中禁止确认。
- 两种标签状态都有 loading、readFailed、writing 三个布尔字段和 error: TagError?。TagItem 提供 id、name（String）与 count（Int）。TagDialogKind 包含 Rename、Delete。TagError 包含 InvalidName、NameConflict、MissingTag、MissingNote、CountChanged、WriteFailed。
- SearchStore 提供 updateKeyword(keyword: String)、toggleTag(id: String)、toggleUntagged()、setDates(period: SearchPeriod, start: SearchDay?, end: SearchDay?)、reset()、refreshTime()。SearchPeriod 的 All、Today、LastWeek、LastMonth、Custom 分别为不限、今天、近七日、近三十日和自定义。SearchDay(year: Int, month: Int, day: Int) 使用本地公历。
- 关键词立即回显，停止输入 250 毫秒后查询。清空关键词、重置、切换标签或改变有效日期范围时立即查询，取消等待中的旧请求。
- `loading` 包含防抖等待时间。首次成功返回后 `hasLoaded` 保持为真，刷新时 `viewState` 保留原列表或空态，不显示刷新动画。仅当 `canSelectResult` 为真时允许定位。失败且有旧结果时显示重试横幅，无结果时显示失败页。
- SearchState 提供 keyword: String、dates: SearchDates（period、start、end 同 setDates 参数）、availableTags: List<TagItem>、selectedIds: List<String>、results: List<SearchResult> 以及布尔字段 untagged、invalidDates、loading、readFailed、tagsFailed、isEmpty、showReadErrorBanner 和派生状态 viewState: ViewState。SearchResult 提供 id、body（String）、createdAtMs（Long）和 tags: List<NoteTag>。
- `tags.TagInputRules.hasNoteBody(input: String): Boolean` 供双端输入栏判定新建文本是否含标签外的有效正文。`tags.TagPreviewFixtures` 与 `search.SearchPreviewFixtures` 供双端预览复用纯内存虚构状态。

## Swift 调用面

`import LazyNotesShared` 后直接引用类型。SKIE 将 Kotlin 枚举导出为小写开头的 Swift 枚举成员，例如 `ViewState.loading`、`AuthMode.register`。对象仍用 `.shared`，文件级常量从 `ProfileStateKt` 读取。

- 通过 `IosTimeline.shared.create(account:replaceDraft:)` 创建 `TimelineStore`。用 `store.state.value` 读取首帧，用 `for await state in store.state` 订阅，按 `sharesRowsWith(previous:)` 复用 `[NoteRow]`。
- `SkieSwiftStateFlow<T>` 和 `SkieSwiftOptionalStateFlow<T>` 共用 [observe](../iosApp/LazyNotes/Core/State/StoreObservation.swift)。游客的空账号是一帧有效状态。页面任务取消仅退订，模型释放时调用 `close()`。账号 Store 由应用持有。
- 通过 `IosTags.shared.createEditor(noteId:account:)`、`IosTags.shared.createManagement(account:)` 和 `IosSearch.shared.create(initialTagId:account:)` 创建整理与检索 Store。无预选或游客账号显式传 `nil`。
- `SearchDay(year:month:day:)` 的三个参数和 `TagItem.count` 均为 `Int32`。`setDates(period:start:end:)` 接收 `SearchPeriod` 和两个 `SearchDay?`。`selectedIds` 为 `[String]`，`results` 为 `[SearchResult]`。
- [订阅检查](../iosApp/LazyNotes/Debug/TimelineSubscriptionCheck.swift)覆盖主线程回调、取消和恢复、整理与检索、游客空值及认证状态。

## 复核步骤

在 shared/ 使用 JDK 25、Gradle Wrapper 9.7.0、Kotlin 2.4.21、AGP 9.3.1。分别在基准与候选版本执行 `./gradlew :shared:compileAndroidMain`，用同一 JDK 在 PowerShell 中输出以下清单。用 Compare-Object 比较两次输出。javap 只辅助检查 JVM 签名，需另核对源码中新类型、参数名、可空性与平台入口。

```powershell
$classes='TimelinePreview','TimelineSnapshot','ViewState','timeline.AndroidTimelineKt','timeline.TimelineStore','timeline.TimelineState','timeline.NoteRow','timeline.TimelinePreviewFixtures','timeline.TimelineError','timeline.Confirmation','timeline.SaveStatus','timeline.ScrollMode','timeline.ScrollRequest','timeline.NoteTag','tags.TagItem','tags.TagError','tags.TagDialogKind','tags.TagManagementDialog','tags.AndroidTagsKt','tags.NoteTagEditorState','tags.NoteTagEditorStore','tags.TagManagementState','tags.TagManagementStore','search.AndroidSearchKt','search.SearchStore','search.SearchState','search.SearchResult','search.SearchDay','search.SearchDates','search.SearchPeriod' | ForEach-Object {"com.lazynotes.shared.$_"}
& "$env:JAVA_HOME/bin/javap" -public -classpath shared/build/classes/kotlin/android/main $classes
```

修改接口时同步更新本页、[变更记录](CHANGELOG.md)和两端调用。Android 在 androidApp/ 执行 `./gradlew :app:assembleDebug`。macOS 按 [iOS 构建说明](../iosApp/README.md)构建，检查生成的 LazyNotesShared 接口和 `-checkTimelineStore` 订阅检查结果。
