# LazyNotesShared 变更记录

## v0.5（开发中 · 鸿蒙功能对齐）

- 鸿蒙导出 `requestNoteSync()`，时间线可单独唤醒笔记和标签同步。前台恢复和网络恢复仍通过 `requestSync()` 同步并回读资料。
- 鸿蒙新增 `isAuthConfigured`、`observeSessionNavigation`、`createAuthStore` 与 `observeAuth`，通过 Ktor Curl 接入共享认证流程。两个 Gradle 工程共用环境常量生成脚本。鸿蒙将会话凭据保存在系统关键资产中，冷启动恢复本地身份后再核验账号访问权限。
- 鸿蒙通过 `createProfileStore(observeStats)` 区分个人主页和个人信息页。`observeProfile` 取代 `observeProfileStats`，回调统一接收一个 `ProfileState`。时间线通过 `observeTimelineIdentity` 独立接收 `ProfileIdentity`。
- 鸿蒙的 `AuthStore` 支持注册时填写昵称和预选头像，`ProfileStore` 新增导出 `snapshot`、昵称编辑与头像更换接口。注册和个人信息页共用账号资料服务。
- 三端在头像上传期间关闭个人信息页时，仍会回收未发布的临时缩略图，保留已生效的头像。鸿蒙文件接口只接受应用缓存目录下的头像缩略图。
- 三端 `AuthState.canSubmit` 和 `AuthStore.submit()` 均在发码期间阻止注册。重发成功时，`AuthStore` 切换验证码会话并清空旧码，失败时保留原会话和输入。
- 向鸿蒙导出 `TagManagementStore` 的重命名、删除和取消操作，以及弹窗快照、写入状态、确认权限与错误类型。三端复用相同的改名校验与删除数量检查。
- 鸿蒙改为启动时调用 `initialize(filesDir, cacheDir)` 绑定持久目录和缓存目录。时间线和个人主页的 Store 创建接口移除 `dir` 参数，沿用原数据库路径。
- 鸿蒙新增 `createTagManagementStore()` 与 `observeTagManagement(store, observer)`，支持订阅游客标签及关联的已保存笔记数，读取失败后可重试。
- 个人主页重试统计时，三端统一显示「统计加载中…」并隐藏重试按钮。再次读取失败后可继续重试。
- 鸿蒙时间线、主页统计、标签与搜索在创建 Store 时固定当前游客或账号空间。个人主页复用该空间的 Room 统计，读取失败后通过 `ProfileStore.retryStats()` 重试。
- 三端输入栏共用 [composerFeedback](API.md#输入校验与反馈tags--timeline) 计算按钮显隐、提交权限、计数与校验提示。
- 鸿蒙直接导出 `TimelineStore`，移除早期会话代理与 `TimelineUpdate` / `TimelineRow` 中间转换模型；ArkTS 与 iOS 共用 `TimelineState.sharesRowsWith` 复用列表数组。
- 鸿蒙 `createTimelineStore(replaceDraft)` 构造时注入草稿回调（隐藏期间仍同步清空已保存编辑的草稿），新增 `observeTimeline` 返回独立可取消的 `FlowSubscription`，并直接导出 `TimelineStore.refreshTime()`。
- 移除 v0.4 验证页专用导出函数（`previewTitle`、`saveGuestNote`、`readGuestNotes`），游客数据库与 Room 六表 v1 保持不变。

## v0.4.0（鸿蒙构建拆分）

- 将标准 KMP（`shared/`）与鸿蒙 CPF KMP（`ohosShared/`）拆分为两个独立 Gradle 工程与版本目录，共享同一份业务源码。
- 废弃此前试验性的 Android SDK Maven 快照分发机制，Android 统一通过组合构建直接消费源码（[ADR 0006](../docs/adr/0006-independent-builds.md)）。

## v0.3.0（账号、同期同步与工具链统一）

- **同步失败隔离与统一校验**：对齐客户端与云函数输入校验，拒绝含 `U+FEFF` 的标签及仅含空白和 `U+FEFF` 的正文；游客合并校验失败整笔回滚；新增 `AccountStore.requestNoteSync()` 与气泡级 `NoteRow.syncFailed` 状态。
- **工具链与 iOS 16 迁移**：Gradle 9.7.0、AGP 9.3.1、Kotlin 2.4.21、Room 3.0.2（保持六表 v1 基线，禁用破坏性重建）；iOS 切换至 SKIE 0.10.17 静态框架（沿用 `LazyNotesShared` 模块名）并支持 iOS 16.0+。
- **账号体系与个人主页**：新增 `AccountStore`、`AuthStore`、`ChangePasswordStore`、`ProfileStore`、`ProfileInputRules` 及对应 Preview Fixtures；接入 Keystore / Keychain 凭据持久化、冷启动无阻塞门控（`SessionNavigationState`）、游客笔记确认合并（`GuestMergeCoordinator`）、改密与注销断点续跑。
- **单库多空间与发件箱**：`notes` / `tags` / `note_tags` 引入 `space_id` 隔离，新增 `sync_operations`、`sync_tombstones`、`sync_cursors` 三表实现同事务入队、增量分页拉取与并发冲突收敛。
- **输入限制**：基于 Unicode 17 扩展字素簇（由 [graphemes.mjs](tools/graphemes.mjs) 生成）限制单条正文 ≤ 1,000 字、去重标签 ≤ 9 个；移除 `TimelineState.title`。

## v0.2.0（2026-12-21）

- 新增 `NoteTagEditorStore`、`TagManagementStore`、`SearchStore`（关键词 250 ms 防抖、本地日期、多标签交集、未分类互斥）与 `TagInputRules.hasNoteBody`。
- 根包新增通用 `ViewState`；调整 `TimelineStore.requestDelete(id)` 为直接删除，`ScrollRequest(id, mode)` 与 `acknowledgeScroll(id)` 统一滚动定位协议。
- Room 升级至 v2（后续在 v0.3.0 重新定版为含同步表的六表 v1）。

## v0.1.0（基准 `3cfc9ef`）

- 提供基础 `TimelineStore`、乐观发送、保存失败单条重试、时间分组与预览快照。
