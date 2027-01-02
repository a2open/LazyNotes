# LazyNotesShared 公开 API 手册

共享层包根为 `com.lazynotes.shared`。Android 直接引用源码；iOS 通过 SKIE 0.10.17 导出为无包名前缀的 `LazyNotesShared` 模块；鸿蒙仅在 `ohosShared/` 中通过 AKInterop 1.3.0 导出标记了 `@KNExportClass(exportAll = true)`、`@KNExportInterface(exportAll = true)` 或 `@KNExportFunction` 的接口（配合 `@KNHide` 排除 `StateFlow` 等不可导出成员）。

本文按**业务模块**列出当前代码的公开签名与使用契约，涵盖 v0.5 阶段 03.2 的昵称与头像接口。

---

## 1. 三端工厂入口速查

除 `AccountStore` 为进程级单例外，其余 Store 均为页面或弹窗独占，必须在主线程创建与调用，离页时调用 `close()`。三端业务工厂统一接收 `accountStore: AccountStore?`，传入 `null` 时进入本机游客空间。鸿蒙在创建 `AccountStore` 或首个 Store 前调用 `kn.initialize(this.context.filesDir, this.context.cacheDir)`，详见[鸿蒙专用导出接口](#8-鸿蒙专用导出接口ohosmain)。

| 模块 | Android 工厂（`com.lazynotes.shared.*`） | Swift 入口（`LazyNotesShared`） | 鸿蒙导出入口（`libkn.so`） |
| --- | --- | --- | --- |
| 时间线 | `timeline.createTimelineStore(context, parent, accountStore = null, replaceDraft)` | `IosTimeline.shared.create(accountStore:replaceDraft:)` | `createTimelineStore(accountStore, replaceDraft)`、`observeTimeline(store, observer)` |
| 标签编辑 | `tags.createNoteTagEditorStore(context, parent, noteId, accountStore = null)` | `IosTags.shared.createEditor(noteId:accountStore:)` | `createNoteTagEditorStore(accountStore, noteId)`、`observeNoteTagEditor(store, observer)` |
| 标签管理 | `tags.createTagManagementStore(context, parent, accountStore = null)` | `IosTags.shared.createManagement(accountStore:)` | `createTagManagementStore(accountStore)`、`observeTagManagement(store, observer)` |
| 组合检索 | `search.createSearchStore(context, parent, initialTagId = null, accountStore = null)` | `IosSearch.shared.create(initialTagId:accountStore:)` | `createSearchStore(accountStore, initialTagId)`、`observeSearch(store, observer)` |
| 账号会话 | `account.createAccountStore(context, parent, environment = DEVELOPMENT_ENVIRONMENT)` | `IosAccount.shared.createDevelopmentStore()` / `create(environment:)` | `createAccountStore()`、`observeSessionNavigation(accountStore, observer)`、`observeGuestMergeDialog(accountStore, observer)`、`observeAccountIdentity(accountStore, observer)` |
| 登录/注册 | `account.createAuthStore(context, parent, accountStore, initialMode = AuthMode.Login)` | `IosAccount.shared.createAuth(accountStore:initialMode:)` | `createAuthStore(accountStore)`、`observeAuth(store, observer)` |
| 修改密码 | `accountStore.createChangePassword()` | `accountStore.createChangePassword()` | `accountStore.createChangePassword()`、`observeChangePassword(store, observer)` |
| 个人主页与个人信息 | `profile.createProfileStore(context, parent, accountStore = null, onRequestSync = ..., observeStats = true, observeExitDialogs = true)` | `IosProfile.shared.create(accountStore:observeStats:observeExitDialogs:onRequestSync:)` | `createProfileStore(accountStore, observeStats, observeExitDialogs)`、`observeProfile(store, observer)` |

---

## 2. 通用基础类型与输入校验

### 通用类型（`com.lazynotes.shared`）

- **`ViewState`**（`@KNExportClass`）：`Loading`、`Failure`、`Empty`、`Success`。供列表与内容区状态布局共用。
- **`TimelinePreview.snapshot(): TimelineSnapshot`**：返回内存联调快照（`title`、`noteId`、`text`），不涉及数据库。

### 输入校验与反馈（`tags` / `timeline`）

- **`tags.TagInputRules`**：
  - `validate(input: String, editing: Boolean): NoteInputStatus`：新建（`editing = false`）先提取空白分隔的 `#标签` 并去重，再校验正文（≤ 1,000 Unicode 17 扩展字素簇）与标签（≤ 9 个）；编辑（`editing = true`）保留字面 `#词` 仅校验正文。
  - `hasNoteBody(input: String): Boolean`：仅用于新建输入，判定去除空白与 `U+FEFF` 后是否含有效正文。
- **`NoteInputStatus`**：只读属性 `bodyCount`、`bodyLimit`（1000）、`excess`、`tagCount`、`tagLimit`（9）、`hasBody`、`hasInvisibleBody`、`hasInvalidTag`、`tooManyTags`、`canSubmit`。
- **`timeline.composerFeedback(text: String, editing: Boolean): ComposerFeedback`**（`@KNExportFunction`）：供三端输入栏统一生成反馈：
  - `showSubmit: Boolean`：是否显示发送/保存按钮。
  - `canSubmit: Boolean`：内容本身是否满足提交条件（页面还需结合 `canWrite` 判定可点状态）。
  - `tagsOnly: Boolean`：新建时仅含标签而无正文。
  - `counter: String?`：超限字数、达到上限起的标签计数，或 `U+FEFF`/不可见正文纠错提示。
  - `warning: Boolean`：是否需要警示配色。

---

## 3. 时间线模块（`timeline`）

### `TimelineStore`

| 成员 | 签名与用途 |
| --- | --- |
| `state` | `StateFlow<TimelineState>`（标有 `@KNHide`，鸿蒙改用 `observeTimeline` 订阅） |
| `snapshot` | `TimelineState`，当前最新快照 |
| `submit(text: String)` | 新建提取标签并异步落库，或保存编辑正文 |
| `retrySave(id: String)` | 按原 ID 与创建时间重试本地写入失败的临时项，不改动当前草稿 |
| `retrySync()` | 云端同步失败时唤醒当前账号的笔记与标签推拉，不重复写入本地 |
| `requestEdit(id: String, hasDraft: Boolean)` | 有草稿时触发放弃确认，否则立即加载原文并调用 `replaceDraft` |
| `cancelEdit()` | 退出编辑模式并清空输入框 |
| `requestDelete(id: String)` | 直接永久删除已保存笔记，或从内存移除保存失败项 |
| `confirm()` / `dismiss()` | 确认放弃草稿并切入编辑 / 仅关闭确认弹窗 |
| `retryRead()` | 处于 `readFailed` 时重新订阅时间线 |
| `locateNote(id: String)` | 发起搜索定位请求（`ScrollMode.Locate`），目标不存在时发布 `MissingNote` |
| `acknowledgeScroll(id: String)` | 列表滚动到位后回执消费 `scrollRequest`（定位模式会触发 1500 ms 高亮） |
| `refreshTime()` | 恢复前台或时区变化时重算时间标签并重置午夜定时器 |
| `close()` | 释放协程作用域与回调引用（不结束 `state` 流） |

### 状态与模型

- **`TimelineState`**：`rows: List<NoteRow>`、`loading: Boolean`、`editingId: String?`、`writing: Boolean`、`confirmation: Confirmation?`、`scrollRequest: ScrollRequest?`、`readyScrollRequest: ScrollRequest?`、`highlightedId: String?`、`error: TimelineError?`、`canWrite: Boolean`、`isEmpty: Boolean`、`viewState: ViewState`、`showReadErrorBanner: Boolean`、`sharesRowsWith(previous: TimelineState): Boolean`。
  *(注：已移除 `TimelineState.title`，首页标题由 `AccountState.timelineTitle` 与 `profile.DEFAULT_TIMELINE_TITLE` 决定。)*
- **`NoteRow`**：`id: String`、`body: String`、`createdAtMs: Long`、`timeLabel: String?`、`saveStatus: SaveStatus`、`tags: List<NoteTag>`、`syncFailed: Boolean`、`canShowMenu: Boolean`、`canEditTags: Boolean`。
  - 本地写入失败由 `TimelineStore.retrySave(id)` 处理；云端上传失败（`syncFailed == true`）调用 `TimelineStore.retrySync()`。
- **`NoteTag`**：`id: String?`、`name: String`（按值比较；待落库临时标签 `id` 为空）。
- **`SaveStatus`**：`Pending`、`Saving`、`Saved`、`Failed`。
- **`ScrollMode` / `ScrollRequest`**：`Tail`、`Locate`；`ScrollRequest(id, mode)`。
- **`Confirmation`**：`id: String`。
- **`TimelineError`**：`ReadFailed`、`WriteFailed`、`MissingNote`。
- **`TimelinePreviewFixtures`**：`empty()`、`populated()`、`savingAndFailed()`、`editing()`、`highlighted()`、`readFailed()`、`discardConfirmation()`。

---

## 4. 标签模块（`tags`）

### `NoteTagEditorStore`

- 状态流：`state: StateFlow<NoteTagEditorState>`
- 方法：`toggleTag(id: String)`、`addTag(name: String): Boolean`、`removeNewTag(name: String)`、`save()`、`retryRead()`、`close()`
- **`NoteTagEditorState`**：`selectedTags: List<NoteTag>`、`availableTags: List<TagItem>`、`loading: Boolean`、`readFailed: Boolean`、`writing: Boolean`、`saved: Boolean`、`error: TagError?`、`tagLimit: Int`、`tooManyTags: Boolean`、`viewState: ViewState`（无 `Empty`）。

### `TagManagementStore`

- 状态流：`state: StateFlow<TagManagementState>`
- 方法：`requestRename(id: String)`、`updateName(name: String)`、`requestDelete(id: String)`、`dismiss()`、`confirmRename()`、`confirmDelete()`、`retryRead()`、`close()`
- **`TagManagementState`**：`tags: List<TagItem>`、`loading: Boolean`、`readFailed: Boolean`、`dialog: TagManagementDialog?`、`writing: Boolean`、`error: TagError?`、`canConfirm: Boolean`、`isEmpty: Boolean`、`viewState: ViewState`、`showReadErrorBanner: Boolean`、`sharesTagsWith(previous: TagManagementState): Boolean`。
- **`TagManagementDialog`**：`kind: TagDialogKind`（`Rename` / `Delete`）、`tag: TagItem`、`renameInput: String`。

### 公共模型与 Fixtures

- **`TagItem`**：`id: String`、`name: String`、`count: Int`。
- **`TagError`**：`InvalidName`、`NameConflict`、`MissingTag`、`MissingNote`、`CountChanged`、`WriteFailed`。
- **`TagPreviewFixtures`**：提供编辑器（含 `editorOverLimit()`）与管理页虚构预览状态。

---

## 5. 检索模块（`search`）

### `SearchStore`

- 状态流：`state: StateFlow<SearchState>`
- 方法：`updateKeyword(keyword: String)`（250 ms 防抖；清空立即查询）、`toggleTag(id: String)`（退出未分类）、`toggleUntagged()`（清空标签多选）、`setDates(period: SearchPeriod, start: SearchDay?, end: SearchDay?)`、`reset()`、`retryRead()`、`refreshTime()`、`close()`
- 页面恢复时调用 `refreshTime()` 校准日期筛选，跨午夜由 Store 自动更新筛选范围。三端搜索页均不订阅时区变化，结果行按读取到的 `createdAtMs` 显示时间。

### 状态与模型

- **`SearchState`**：`keyword: String`、`dates: SearchDates`、`invalidDates: Boolean`、`availableTags: List<TagItem>`、`selectedIds: List<String>`、`untagged: Boolean`、`results: List<SearchResult>`、`loading: Boolean`、`readFailed: Boolean`、`tagsFailed: Boolean`、`hasLoaded: Boolean`、`canSelectResult: Boolean`、`isEmpty: Boolean`、`viewState: ViewState`、`showReadErrorBanner: Boolean`。
- **`SearchResult`**：`id: String`、`body: String`、`createdAtMs: Long`、`tags: List<NoteTag>`。
- **`SearchPeriod`**：`All`、`Today`、`LastWeek`、`LastMonth`、`Custom`。
- **`SearchDay(year: Int, month: Int, day: Int)`**、`SearchDates(period, start, end)`、`SearchPreviewFixtures`。

---

## 6. 账号与认证模块（`account`）

### `AccountStore`（进程级单例）

| 成员 | 用途 |
| --- | --- |
| `isConfigured: Boolean` | 是否配置了有效的 CloudBase 国内站环境 ID；为假时隐藏登录注册入口 |
| `isSessionReady: Boolean` | 本机凭据读取是否已完成（不阻塞游客启动，后续网络刷新不重置） |
| `navigation: StateFlow<SessionNavigationState>` | 根导航订阅源（`isSessionReady`、`sessionKey`），仅在就绪或会话代次切换时重建导航 |
| `state: StateFlow<AccountState?>` | 当前业务会话（空值表示游客或尚未读取完；令牌不进入页面状态） |
| `guestMergeDialog: StateFlow<GuestMergeDialogState?>` | 登录后检测到本机游客笔记时发布的合并弹窗 |
| `confirmGuestMerge()` / `dismissGuestMerge()` | 单事务迁入全部当前游客笔记并唤醒同步 / 保留游客笔记 |
| `requestSync()` / `requestNoteSync()` | `requestSync` 同时同步笔记并回读远端资料；`requestNoteSync` 仅唤醒笔记与标签推拉 |
| `canOpenAuth(): Boolean` | 进入认证页前检查是否已配置环境、未进入注销清理且处于游客或需重新登录态 |
| `createChangePassword(): ChangePasswordStore` | 为改密弹窗创建独立状态机 |
| `close()` | 释放后台任务与网络客户端（保留本机恢复凭据） |

- **`AccountAccess`**：`Pending`（待服务端核验，暂停同步）、`Active`（核验通过，允许同步与编辑资料）、`ReauthenticationRequired`（明确拒绝，需重新登录）。
- **`AccountState`**：`sessionKey: String`、`userId: String`、`access: AccountAccess`、`nickname: String?`、`email: String?`、`avatarUrl: String?`、`timelineTitle: String`、`displayName: String`。
- **`GuestMergeDialogState`**：`email: String`、`noteCount: Int`、`merging: Boolean`、`failed: Boolean`、`needsCorrection: Boolean`、`canConfirm: Boolean`、`canDismiss: Boolean`。其中 `needsCorrection` 为真表示游客笔记含不合规内容，需回到游客空间修正。

### `AuthStore`、`ChangePasswordStore` 与规则

- **`AuthStore`**：
  - 状态：`state: StateFlow<AuthState>`、`snapshot: AuthState`
  - 方法：`switchMode()`、`updateEmail(input)`、`updatePassword(input)`、`updateVerificationCode(input)`、`updateNickname(input)`、`replaceAvatar(sourcePath)`、`clearAvatar()`、`sendVerificationCode()`、`submit()`、`close()`
  - 请求发码期间，`canSubmit` 为假，直接调用 `submit()` 也会被忽略。发码成功时替换验证码会话、清空 `verificationCode` 并开始 60 秒倒计时，保留密码。重发失败时保留原会话和输入。
  - 注册提交先校验密码强度，再用当前验证码会话核销输入的验证码。验证码是否有效由服务端判断。
  - 关联类型：`AuthMode`（`Login`、`Register`）、`AuthFailureReason`、`AuthInputRules`（`PASSWORD_MIN_LENGTH`、`PASSWORD_MAX_LENGTH`、`normalizeEmail`、`isValidEmail`、`isValidVerificationCode`、`isRegistrationPasswordValid`）、`AuthPreviewFixtures`（含 `guestMergeInvalidInput()`）。
- **`ChangePasswordStore`**：
  - 状态：`state: StateFlow<ChangePasswordState>`（`busy`、`sent`、`completed`、`message`）
  - 方法：`sendCode()`、`submit(old, password, confirmation, code)`、`close()`

---

## 7. 个人主页与退出注销模块（`profile`）

### `ProfileStore`

- 状态：`state: StateFlow<ProfileState>`、`snapshot: ProfileState`
- 资料与同步方法：`openNicknameEditor()`、`updateNicknameDraft(input)`、`dismissNicknameEditor()`、`saveNickname()`、`replaceAvatar(sourcePath)`、`requestManualSync()`、`retryStats()`、`dismissError()`
- `ProfileStats.loading` 与 `readFailed` 互斥。读取失败后，`retryStats()` 保留上次计数，立即进入加载态并清除统计错误。加载期间重复调用无效。成功后显示最新计数，再次失败时恢复重试入口。
- 退出与注销方法：`requestSignOut()`、`dismissSignOutDialog()`、`confirmSignOut()`、`requestDeleteAccount()`、`dismissDeleteAccountDialog()`、`sendDeleteCode()`、`updateDeleteCode(input)`、`confirmDeleteAccount()`、`close()`

### 模型与常量

- 顶层常量（Swift 位于 `ProfileStateKt`）：`DEFAULT_TIMELINE_TITLE`（`"懒人笔记"`）、`DEFAULT_PROFILE_NAME`（`"懒人"`）、`NICKNAME_LIMIT`（`24`）。
- **`ProfileInputRules`**：`normalizeNickname`、`nicknameLength`、`isNicknameValid`、`timelineTitle`、`profileDisplayName`。
- **`ProfileState`**：`identity: ProfileIdentity`、`stats: ProfileStats`、`syncStatus: ProfileSyncStatus`、`nicknameDraft: String?`、`savingNickname: Boolean`、`uploadingAvatar: Boolean`、`signOutDialog: SignOutDialogState?`、`deleteAccountDialog: DeleteAccountDialogState?`、`deletionPostponed: Boolean`、`error: ProfileError?`、`canEditProfile: Boolean`、`canSaveNickname: Boolean`。
- 枚举与辅助类型：`ProfileSyncStatus`（`Idle`、`Syncing`、`Offline`、`Failed`、`ContentRejected`、`Conflict`、`ReauthenticationRequired`）、`ProfileError`、`SignOutDialogState`、`DeleteAccountDialogState`（含 `cleanupStarted` 断点续跑标记）、`DeleteAccountStep`、`DeleteAccountError`、`ProfilePreviewFixtures`（含 `reauthenticationRequired()`）。

---

## 8. 鸿蒙专用导出接口（`ohosMain`）

在 `ohosShared/` 构建中，[OhosAccount.kt](shared/src/ohosMain/kotlin/com/lazynotes/shared/account/OhosAccount.kt)、[OhosSearch.kt](shared/src/ohosMain/kotlin/com/lazynotes/shared/search/OhosSearch.kt)、[OhosTimeline.kt](shared/src/ohosMain/kotlin/com/lazynotes/shared/timeline/OhosTimeline.kt)、[OhosProfile.kt](shared/src/ohosMain/kotlin/com/lazynotes/shared/profile/OhosProfile.kt)、[OhosTags.kt](shared/src/ohosMain/kotlin/com/lazynotes/shared/tags/OhosTags.kt) 与 [TimelineFeedback.kt](shared/src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineFeedback.kt) 通过 `libkn.so` 向 ArkTS 提供以下接口。

### 初始化与认证

- [`initialize(filesDir: string, cacheDir: string): void`](shared/src/ohosMain/kotlin/com/lazynotes/shared/platform/OhosEnvironment.kt) 由 `EntryAbility.onCreate` 在主线程调用。`filesDir` 用于持久化数据库，`cacheDir` 用于临时头像缩略图。两者必须是非根绝对路径，同一进程重复初始化时两条路径都必须与首次一致。数据库在首次访问仓储时打开。
- `createAccountStore(): AccountStore` 在 `initialize(...)` 之后由 `EntryAbility.onCreate` 在主线程创建进程级账号协调器，释放时调用 `accountStore.close()`。动作与查询直接作为 `AccountStore` 实例方法导出：
  - `accountStore.isConfigured`：检查构建时的 CloudBase 环境配置，未配置时隐藏认证入口。
  - `accountStore.canOpenAuth()`：进入认证页前的实时准入校验。
  - `accountStore.requestSync()`：回到前台或默认网络恢复时，待核验会话重试认证，活跃会话唤醒当前账号的笔记与标签推拉并回读远端资料。
  - `accountStore.requestNoteSync()`：由时间线云端同步失败感叹号调用，仅唤醒笔记与标签推拉及离线核验，不重复回读远端资料。
  - `accountStore.confirmGuestMerge()` / `accountStore.dismissGuestMerge()`：确认迁入游客笔记或暂不合并。
  - `accountStore.createChangePassword()`：创建改密弹窗会话，配合 `observeChangePassword(store, observer)` 订阅。
- `observeSessionNavigation(accountStore: AccountStore, observer: (state: SessionNavigationState) => void): FlowSubscription` 由根组件在主线程订阅并在销毁时取消。`isSessionReady` 为真后才创建导航栈。此时 `sessionKey` 为 `null` 表示游客，非空表示账号会话代次。代次变化时重建整个栈。
- `observeGuestMergeDialog(accountStore: AccountStore, observer: (dialog: GuestMergeDialogState | null) => void): FlowSubscription` 由根组件订阅。登录或注册检测到本机游客笔记时发布 `GuestMergeDialogState`（含 `email`、`noteCount`、`merging`、`failed`、`needsCorrection`、`canConfirm`、`canDismiss`），合并中锁定关闭。
- `observeAccountIdentity(accountStore: AccountStore, observer: (identity: ProfileIdentity) => void): FlowSubscription` 在主线程独立交付已保存的身份资料。时间线用 `timelineTitle` 和 `avatarPath` 更新顶栏和气泡头像，无需重新读取笔记数组。隐藏时调用 `cancel()`，恢复时重新订阅。
- `createAuthStore(accountStore: AccountStore | null): AuthStore` 在主线程创建登录表单。通过 `switchMode()` 切换注册，通过 `updateEmail`、`updatePassword`、`updateVerificationCode` 更新输入，通过 `sendVerificationCode()` 发码，通过 `submit()` 提交。出栈调用 `close()`。
- `observeAuth(store: AuthStore, observer: (state: AuthState) => void): FlowSubscription` 在主线程交付最新表单。隐藏时取消订阅，恢复时重新订阅同一 Store。用 `inputsEnabled`、`canSendCode` 和 `canSubmit` 控制编辑与提交，按 `error` 展示错误。表单包含密码和验证码，禁止记录或持久化快照。
- 注册资料可跳过。`AuthStore.updateNickname(input: string)` 更新 `nickname` 和 `nicknameTooLong`。`replaceAvatar(sourcePath: string)` 暂存本地缩略图，`clearAvatar()` 移除预选头像。`AuthState.avatarPath` 为 `null` 表示未选择。注册核验通过后，账号会话接管待上传的缩略图，表单关闭时只回收未移交的文件。

鸿蒙冷启动通过系统关键资产与本地资料快照恢复会话。时间线、主页统计、标签和检索共用 [currentNotesSource](shared/src/ohosMain/kotlin/com/lazynotes/shared/notes/OhosNotes.kt)，按显式传入的 `accountStore` 在创建 Store 时固定游客或账号空间，重试仍访问原空间。登录后按用户确认迁入游客笔记，[syncRepository](shared/src/ohosMain/kotlin/com/lazynotes/shared/notes/OhosNotes.kt) 在 IO 线程复用同一进程数据库，按账号隔离待发队列和增量游标。

### 时间线

- `createTimelineStore(accountStore: AccountStore | null, replaceDraft: (text: string) => void): TimelineStore` 在主线程创建当前空间的时间线会话。
- `observeTimeline(store: TimelineStore, observer: (state: TimelineState) => void): FlowSubscription` 在主线程交付笔记列表、编辑及滚动等状态，首帧可能同步到达。隐藏时取消订阅，销毁时调用 `store.close()`。
- `composerFeedback(text: string, editing: boolean): ComposerFeedback`。

### 个人主页与个人信息

- `createProfileStore(accountStore: AccountStore | null, observeStats: boolean, observeExitDialogs: boolean): ProfileStore` 在主线程创建独立会话。后两个参数分别控制统计查询与退出弹窗订阅。个人主页传 `true, true`，个人信息页传 `false, false`。
- `observeProfile(store: ProfileStore, observer: (state: ProfileState) => void): FlowSubscription` 在主线程交付一个 `ProfileState`，首帧可能同步到达。隐藏时取消订阅，恢复时重新订阅同一 Store，出栈时调用 `close()`。`store.snapshot` 可同步读取最新状态。
- `state.identity` 和时间线身份回调共用 `ProfileIdentity`。鸿蒙导出的字段有 `signedIn`、`email`、`customNickname`、`avatarPath`、`timelineTitle`、`displayName`、`subtitle` 和 `nicknameSummary`。邮箱只读，`email`、`customNickname` 与 `avatarPath` 均可为 `null`。未设置昵称时，首页标题为「懒人笔记」，主页名称为「懒人」，昵称摘要为「未设置」。
- `state.stats` 为 `ProfileStats`，提供 `noteCount`、`tagCount`、`loading` 和 `readFailed`。前两项分别统计已保存笔记和有关联的标签。读取失败时调用 `retryStats()` 重试。
- `state.canEditProfile` 控制昵称和头像入口。只有账号核验通过且没有正在进行的资料写入时才允许编辑。
- `openNicknameEditor()` 打开编辑器，`updateNicknameDraft(input: string)` 更新草稿，`dismissNicknameEditor()` 取消编辑。`nicknameDraft` 为 `null` 表示编辑器关闭，空串或纯空白可保存以恢复默认称呼。`canSaveNickname` 为真时可调用 `saveNickname()`，`savingNickname` 为真时禁止修改和取消。昵称去除首尾空白后最多 24 个扩展字素簇。
- 个人信息页调用 `replaceAvatar(sourcePath: string)` 发起上传，`uploadingAvatar` 表示上传中。选图返回时先检查 `store.snapshot.canEditProfile`，并确认 `nicknameDraft` 为 `null`。注册和个人信息页都传入 `cacheDir/avatars/avatar_*.jpg` 的绝对路径，由 [OhosAvatarFileStore](shared/src/ohosMain/kotlin/com/lazynotes/shared/profile/OhosAvatarFileStore.kt) 读取和清理。
- `ProfileStore.requestManualSync(): void` 由个人主页在主线程调用。游客、已关闭或同步中的会话忽略请求。待核验时允许重连，需重新登录时发布 `ProfileError.SyncUnavailable`。其他情况清除错误并调用账号的 `requestSync()`。
- 用 `parseProfileSyncStatus(state.syncStatus)` 更新同步状态和重试入口，用 `parseProfileError(state.error)` 处理昵称超长、保存失败和头像上传失败等错误。昵称保存失败时保留草稿，头像上传失败时保留原头像。

### 标签与检索

- `createNoteTagEditorStore(accountStore: AccountStore | null, noteId: string): NoteTagEditorStore` 在主线程为 `canEditTags` 为真的笔记创建独立会话。取消时直接关闭，写入期间禁止关闭，收到 `saved` 后关闭并由时间线观察更新。
- `observeNoteTagEditor(store: NoteTagEditorStore, observer: (state: NoteTagEditorState) => void): FlowSubscription` 在主线程交付快照，首帧可能同步到达。编辑器销毁时先取消订阅，再关闭会话。`sharesAvailableTagsWith(previous)` 为真时复用候选数组。
- `createSearchStore(accountStore: AccountStore | null, initialTagId: string | null): SearchStore` 在主线程创建当前空间的检索会话，普通入口传 `null`，标签入口传稳定 ID。用 `updateKeyword(keyword)` 更新输入，`toggleTag(id)` 切换标签交集，`toggleUntagged()` 切换未分类，`reset()` 清除全部条件，`retryRead()` 恢复失败的订阅。出栈调用 `close()`。
- `searchDay(year, month, day): SearchDay` 从本地公历分量构造日期，月份从 1 开始。`setDates(period, start, end)` 使用原生 `SearchPeriod`，预设传两个 `null`，自定义区间包含首尾。恢复已有会话时调用 `refreshTime()` 校准日期筛选。
- `observeSearch(store: SearchStore, observer: (state: SearchState) => void): FlowSubscription` 在主线程交付快照，首帧可能同步到达。隐藏时取消订阅。鸿蒙读取 `keyword`、`dates`、`invalidDates`、`availableTags`、`selectedIds`、`untagged`、`loading`、`readFailed`、`tagsFailed` 和 `results`。展示沿用 `viewState` 和 `showReadErrorBanner`，仅当 `canSelectResult` 为真时允许点击定位。通过 `sharesTagsWith(previous)`、`sharesSelectionWith(previous)` 和 `sharesResultsWith(previous)` 分别复用候选标签、已选 ID 和结果数组。
- `createTagManagementStore(accountStore: AccountStore | null): TagManagementStore` 在主线程创建当前空间的标签会话，与时间线共用持久目录。调用 `requestRename(id)`、`updateName(name)`、`confirmRename()` 重命名，调用 `requestDelete(id)`、`confirmDelete()` 删除。两种弹窗共用 `dismiss()`，读取失败用 `retryRead()`，离页用 `close()`。
- `observeTagManagement(store: TagManagementStore, observer: (state: TagManagementState) => void): FlowSubscription` 在主线程交付快照，首帧可能同步到达。隐藏时取消订阅，出栈时关闭会话。
- 列表读取 `tags`、`viewState`、`loading` 和 `showReadErrorBanner`。每个 `TagItem` 提供稳定的 `id`、不含井号的 `name` 和已保存笔记数 `count`。当 `sharesTagsWith(previous)` 返回真时可复用上次的数组。
- 弹窗由 `dialog` 控制，`null` 表示关闭。改名使用 `dialog.renameInput`，删除使用 `dialog.tag.count`。按 `canConfirm` 启用确认按钮，`writing` 期间拦截取消和返回。`readFailed` 时保留弹窗并允许重试读取。`error` 为 `CountChanged` 时展示更新后的确认数量，等待用户再次确认。

### ArkTS 使用约束

- 时间线首次收到列表时读取 `state.rows`，后续通过 `state.sharesRowsWith(previous)` 判断是否复用原数组引用。身份订阅不提供 `rows`。
- AKInterop 可能为同一枚举返回不同包装对象，应使用 `harmonyApp` 自动生成的 [SharedEnums.ts](../harmonyApp/entry/src/main/ets/core/generated/SharedEnums.ts) 中的 `parseAuthMode`、`parseAuthFailureReason`、`parseViewState`、`parseSaveStatus`、`parseTimelineError`、`parseTagDialogKind`、`parseTagError`、`parseProfileSyncStatus` 和 `parseProfileError` 转成字符串枚举比较，勿用 `===` 比较原生包装对象。

---

## 9. Swift 调用约定与接口复核

### Swift（`import LazyNotesShared`）

- SKIE 0.10.17 将 Kotlin 枚举导出为小写开头的 Swift 枚举（如 `ViewState.loading`、`AuthMode.register`）；Kotlin `object` 通过 `.shared` 访问；文件级常量从 `ProfileStateKt` 读取。
- `SkieSwiftStateFlow<T>` 与 `SkieSwiftOptionalStateFlow<T>` 共用 [StoreObservation.swift](../iosApp/LazyNotes/Core/State/StoreObservation.swift)，通过 `for await state in store.state` 消费，注意 `AccountState?` 首帧 `nil` 属于有效游客状态。
- `SearchDay(year:month:day:)` 参数与 `TagItem.count` 在 Swift 侧为 `Int32`。

### 公共签名复核命令

修改共享公开接口时，需同步更新本手册、[CHANGELOG](CHANGELOG.md) 以及三端调用方。可在 `shared/` 下编译 Android 主目标并用 `javap` 核对 JVM 公开签名，随后跑通各端构建：

```sh
cd shared
./gradlew :shared:compileAndroidMain
```

- Android 构建验证：`cd androidApp && ./gradlew :app:assembleDebug`
- iOS 构建与 `-checkTimelineStore` 自检：按 [iosApp/README.md](../iosApp/README.md) 执行
- 鸿蒙声明核对：构建 Debug HAP 检查 `harmonyApp/entry/src/main/cpp/types/libkn/ffi_export.d.ts` 与 `SharedEnums.ts`
