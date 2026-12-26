# :shared 模块

| 源集 | 当前职责 |
|---|---|
| commonMain | 时间线状态、账号与个人主页、笔记与标签管理、组合检索、标签解析及 Room v1 多空间与同步持久化 |
| androidMain | Android 本地数据库路径、Keystore 会话存储和平台构造入口 |
| iosMain | iOS 本地数据库路径、Keychain 会话存储和 Swift 可取消订阅桥接 |
| commonTest | 时间线与标签规则、空间隔离、同步队列与恢复、组合检索、异常回滚和并发测试 |

共享库向上提供数据和行为，保持对两端应用模块零依赖。Room 导出的版本化结构放在本模块的 schemas/。

## 从一条笔记读懂代码

第一次读建议从 [TimelineStore.submit](src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineStore.kt) 开始。跟着「发送」读到写入，再沿「刷新」回到首页。图中四个 Store 已全部在共享层实现并完成 Android 与 iOS 双端接入（v0.2.0）。

```mermaid
flowchart TD
    Home[TimelineStore] --> Writer[TimelineWriter]
    Writer --> Notes[NoteRepository]
    Home -->|订阅时间线| Notes
    Home -->|新建时解析| Parser[TagParser]
    Search[SearchStore] --> Query[NoteSearchRepository]
    Manage[TagManagementStore] --> Session[TagSession]
    Search --> Session
    Editor[NoteTagEditorStore] --> Session
    Editor --> Notes
    Session -->|观察候选标签| Tags[TagRepository]
    Manage -->|改名与删除| Tags
    Notes --> Room[RoomNoteRepository]
    Query --> Room
    Tags --> Room
    Room -->|时间线与检索| Reads[NoteQueries]
    Reads --> Dao[NoteDao]
    Room -->|写入与标签计数| Dao
    Dao --> DB[(SQLite)]
```

### 发送与刷新

1. **发送**　首页创建带 ID 的笔记，先显示待保存行。[TimelineWriter](src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineWriter.kt) 调用 `insert(note, pending.names)`。失败重试复用 PendingNote 中的 ID、正文和标签名，不读取新草稿。
2. **写入**　[RoomNoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt) 按绑定的 [NoteSpace](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteSpace.kt)（`guest` 或 `account:<uid>`）校验输入，并在同一个 `withWriteTransaction` 写事务内完成笔记与标签关联更新；若属于账号空间，同事务递增 `local_rev` 并写入 [SyncDao](src/commonMain/kotlin/com/lazynotes/shared/sync/SyncDao.kt) 待发队列或删除标记。任一步写入失败，整次回滚。
3. **刷新**　[NoteQueries.observeNotes](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteQueries.kt) 监听三张业务表并按 `space_id` 过滤与去重。每次在同一读事务内读取正文和标签，按笔记 ID 装配。时间线升序，检索倒序。首页收到已提交列表后按 ID 与待保存行合并。

### 页面状态如何协作

- [TimelineStore](src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineStore.kt) 持有首页状态。搜索定位按请求序号回执，旧回执不能结束新定位。目标删除时结束定位并提示缺失。
- [NoteTagEditorStore](src/commonMain/kotlin/com/lazynotes/shared/tags/NoteTagEditorStore.kt) 只保存单条笔记的临时选择。写入成功可能先于标签 ID 回传，打开前检查最新行的 `canEditTags`。
- [TagManagementStore](src/commonMain/kotlin/com/lazynotes/shared/tags/TagManagementStore.kt) 管理全库改名和删除。确认数量以用户看到的值为准，变化后再次确认。
- [SearchStore](src/commonMain/kotlin/com/lazynotes/shared/search/SearchStore.kt) 管理条件和结果。非空关键词防抖 250 毫秒，等待与查询共用同一个协程任务。切换条件时取消旧查询，发布前再核对请求序号，防止旧结果覆盖新输入。

后三个 Store 各自持有一个 [TagSession](src/commonMain/kotlin/com/lazynotes/shared/tags/TagSession.kt)，关闭页面时取消本页任务。可从[真实临时库联测](src/commonTest/kotlin/com/lazynotes/shared/notes/OrganizationContract.kt)跟读四个 Store 的协作过程。

### 何时调整检索

保留 Room 子串查询和现有防抖。[规模测试](src/commonTest/kotlin/com/lazynotes/shared/notes/SearchScale.kt)的短英文样本用于回归结果与顺序。出现可复现的慢查询或容量目标上调时，在低端目标机用 1,000 和 10,000 条接近实际长度的虚构中文笔记，测无命中、少量命中、多标签和无筛选。每组预热后至少执行 30 次，分别记录防抖、SQL、标签装配和首屏绘制耗时。

只有关键词扫描占慢请求的主要耗时才验证全文索引。建议同机慢场景 P95 至少下降 20%，中文任意子串、英文大小写、日期、标签交集、未分类、排序与定位结果全部一致，再权衡写入耗时和库体积。

### 修改功能时先看哪个接口

| 要改的行为 | 入口 | 可对照的测试 |
|---|---|---|
| 发送、编辑、删除、给单条笔记换标签 | [NoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteRepository.kt) | [基础读写](src/commonTest/kotlin/com/lazynotes/shared/notes/NoteRepositoryContract.kt)、[标签替换](src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt) |
| 关键词、日期、多个标签取交集 | [NoteSearchRepository 和 NoteQuery](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteSearchRepository.kt) | [组合检索](src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt)、[正文读取次数](src/commonTest/kotlin/com/lazynotes/shared/notes/NoteReadContract.kt) |
| 全库标签计数、改名、确认删除 | [TagRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/TagRepository.kt) | [冲突与回滚](src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt) |
| 空间隔离、待同步队列与游标 | [RoomSyncRepository](src/commonMain/kotlin/com/lazynotes/shared/sync/RoomSyncRepository.kt) | [空间隔离](src/commonTest/kotlin/com/lazynotes/shared/notes/SpaceIsolationContract.kt)、[同步持久化](src/commonTest/kotlin/com/lazynotes/shared/sync/SyncQueueContract.kt) |

[ProcessNotes](src/commonMain/kotlin/com/lazynotes/shared/notes/NotesDatabase.kt) 统一初始化进程数据库。页面按空间创建轻量 [RoomNoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt)，上传任务按账号直接创建 [RoomSyncRepository](src/commonMain/kotlin/com/lazynotes/shared/sync/RoomSyncRepository.kt)。两个仓储共用同一数据库，任一方都可先启动。

### 新建时传名称，读取后用 ID

以「骑行 #户外 #运动 #户外」为例，首页在新建分支调用 [parseNewNote](src/commonMain/kotlin/com/lazynotes/shared/tags/TagParser.kt)，得到正文「骑行」和有序名称「户外、运动」。写入时调用 `insert(note, tagNames)`，此时 `note.tags` 必须为空。编辑正文和升级旧库都跳过解析。

保存后，[tags 和 note_tags](src/commonMain/kotlin/com/lazynotes/shared/notes/TagEntity.kt) 分别保存标签身份和笔记关联。已有标签用 `TagChoice.Existing(id)`，新名称用 `TagChoice.New(name)`。移除单条笔记的标签用 `replaceTags`，传空列表即未分类。全局删除用 `deleteTag`，先复核关联数量，保留正文。

## 空间隔离与同步队列数据流向

Room 采用单库分空间和事务发件箱（Transactional Outbox）。[六表 v1](schemas/com.lazynotes.shared.notes.NotesDatabase/1.json) 是迁移起点，包含三张业务表和同步队列、删除标记、游标三张同步表。

- 早期单表 v1 与当前库同号但结构不同。它和开发版 v2、v5 等旧库均不自动迁移。首次访问失败时保留原库，避免丢失游客笔记和未上传操作。开发调试时先备份，确认数据可丢弃后才能手动重置测试库。
- 后续变更表结构时递增数据库版本，保留旧 schema，导出新 schema，在 [openNotesDatabase](src/commonMain/kotlin/com/lazynotes/shared/notes/NotesDatabase.kt) 注册迁移，并用带数据的旧库验证升级与重开。

- **本地业务入口 [RoomNoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt)**：绑定单个 [NoteSpace](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteSpace.kt)（游客 `"guest"` 或账号 `"account:<uid>"`）。页面增删改只调它；当绑定的是账号空间时，它会在**同一个 SQLite 写事务**内同时更新业务表并把操作登记进待发队列。
- **同步持久化入口 [RoomSyncRepository](src/commonMain/kotlin/com/lazynotes/shared/sync/RoomSyncRepository.kt)**：仅接受 `NoteSpace.Account`，专供云端同步协调器（v0.3 阶段 04 接入，阶段 03 由 [SyncQueueContract](src/commonTest/kotlin/com/lazynotes/shared/sync/SyncQueueContract.kt) 模拟驱动）读取待发队列、确认云端回执及落库远端增量页。

所有数据按以下 **3 条独立流向**运转：

### 流向 1：本地写入、即时上屏与后台上传销账

以账号 `u1` 发送 **`"开会 #日常"`**（`id = "n1"`）为例，数据进入 `RoomNoteRepository` 后在同一写事务内一分为二：左路写业务表立即刷新 UI（不等网络），右路压成 JSON 快照进入 `sync_operations` 等待上传与回执销账。

```mermaid
sequenceDiagram
    participant UI as 页面 TimelineStore
    participant NoteRepo as RoomNoteRepository
    participant BizDB as 业务表 notes+tags
    participant QueueDB as 同步表 operations+tombstones
    participant SyncRepo as RoomSyncRepository
    participant Cloud as 同步协调器与云端

    UI->>NoteRepo: 1. insert(Note("n1","开会"), ["日常"])
    Note over NoteRepo,QueueDB: 同一个 SQLite 写事务（入队异常则业务表一并回滚）
    NoteRepo->>BizDB: 2a. 写入笔记与标签关联 (space_id 为账号 u1, local_rev=1)
    NoteRepo->>QueueDB: 2b. SyncPayloadCodec 编码 JSON，依序追加 PENDING (op-1标签, op-2笔记)

    BizDB-->>UI: 3. 表变化触发 observeNotes 拼装 List<Note>，气泡立刻上屏

    Note over QueueDB,Cloud: 异步上传与销账（游客模式 syncEnabled=false，跳过 2b 及以下步骤）
    Cloud->>SyncRepo: 4. observeHead() 唤醒同一会话的消费者
    SyncRepo->>QueueDB: 5. claimHead() 按 queue_seq 取队首并标记发送中
    QueueDB-->>Cloud: 逐条发送，op-1 确认后再处理 op-2
    Cloud->>Cloud: 6. 调用云函数 syncPush 上传
    Cloud->>SyncRepo: 7. 收到匹配回执后调用 acknowledgeOperation("op-2", serverSeq)
    SyncRepo->>QueueDB: 8. 按 op_id 精确删除 op-2（期间产生的新修改 op-3 保留待发）
```

[AccountSync](src/commonMain/kotlin/com/lazynotes/shared/account/AccountSync.kt) 在有效会话内启动单个 [SyncWorker](src/commonMain/kotlin/com/lazynotes/shared/sync/SyncWorker.kt)。队首变化自动唤醒，连续唤醒会合并。时间线重试和游客合并成功调用 `AccountStore.requestNoteSync()`。个人主页手动同步、回到前台和网络恢复调用 `requestSync()`，同时回读资料。两个入口都能恢复待核验会话。见[请求计数测试](src/commonTest/kotlin/com/lazynotes/shared/sync/SyncProfileContract.kt)。

单次发送上限 30 秒，失败后按 1 至 60 秒指数退避。队首未确认时同账号后续操作等待，持续无效的请求会阻塞该账号队列。进程退出后依靠下次登录恢复。

- **在途连续编辑与中断恢复**：若 `op-2`（`rev=1`）还在 `IN_FLIGHT` 时用户把正文改成 `"开会改期"`，`edit()` 会把 `local_rev` 升为 `2` 并新插入一条 `op-3`；`op-2` 的回执到达只删除 `op-2`，不会误清 `op-3`。若进程中断重启，启动时调用 `recoverInterruptedOperations()` 将残留的 `IN_FLIGHT` 复位回 `PENDING`，沿用原 `op_id` 供云端幂等去重。
- **永久删除防复活**：调用 `delete("n1")` 时，同事务内删除 `notes` 行、在 `sync_tombstones` 写入删除墓碑、调用 `purgeUpserts` 擦除队列里尚未发完的旧正文快照，并入队一条 `payloadJson = null` 的 `DELETE` 操作。已立墓碑的 `id` 后续禁止通过本地 `insert` 复活。

### 流向 2：远端增量拉取落库（防死循环回传）

登录或手动唤醒时，账号队列清空后由 [CloudBasePull](src/commonMain/kotlin/com/lazynotes/shared/sync/CloudBasePull.kt) 逐页读取。每页之间先发送新增本地操作。`RoomSyncRepository.receivePage` 校验顺序，在 `applyPullPage` 的写事务中复核请求游标和待发版本。冲突时保留本地输入和原游标，上传后重拉。

[RemotePageWriter](src/commonMain/kotlin/com/lazynotes/shared/sync/RemotePageWriter.kt) 依次处理删除、标签、笔记和有序关联。补充标签可以带回主列表上限之后的改名或删除，不推进游标。缺少引用且没有删除标记时回滚整页。删除记录清除旧编辑，远端写入不入队。重置游标时保留本地删除标记。

同名标签按原始 ID 存储，界面按比较键合并显示，以同组最小 ID 作为显示项。检索与数量统计覆盖整组并按笔记去重。远端事件只修改指定 ID，本地管理页改名和删除覆盖对应整组。账号空间解除最后一条本地关联时只隐藏标签，避免向云端误发永久删除。游客空间仍自动清理。见[跨页标签测试](src/commonTest/kotlin/com/lazynotes/shared/sync/PullTagContract.kt)。

```mermaid
sequenceDiagram
    participant Cloud as 同步协调器与云端
    participant SyncRepo as RoomSyncRepository
    participant CursorDB as 游标表 sync_cursors
    participant BizDB as 业务表 notes+tags
    participant QueueDB as 队列表 sync_operations
    participant UI as 页面 TimelineStore

    Cloud->>SyncRepo: 1. loadCursor() 读取上次拉取断点 (如 seq=10)
    Cloud->>Cloud: 2. 调用 syncPull，取回变更页和引用标签
    Cloud->>SyncRepo: 3. receivePage(请求游标, 变更页)
    Note over SyncRepo,BizDB: 同一个 SQLite 写事务（中途抛错则业务变更与游标一起回滚）
    SyncRepo->>BizDB: 4a. 直调 noteDao 写入或 applyRemoteNoteUpdate/TagUpdate（保留 local_seq）
    SyncRepo->>CursorDB: 4b. upsertCursor 推进游标至 seq=20
    Note over QueueDB: 只清理被删除覆盖的旧编辑，不创建回传操作

    BizDB-->>UI: 5. 业务表变化触发 observeNotes，页面自动展示远端最新内容
```

### 流向 3：游客笔记确认合并（单事务直接迁入）

[GuestMergeCoordinator](src/commonMain/kotlin/com/lazynotes/shared/sync/GuestMergeCoordinator.kt) 由调用方传入数据库和当前账号会话直接创建。预览提供目标邮箱和可迁入数量，拒绝时直接丢弃预览。确认时在单个 SQLite 写事务内复核会话代次与邮箱，将当前游客笔记迁入目标账号空间（同步登记待发操作）并清空游客源。断网或重启后由账号自身的持久化同步队列自动续传，不再维护跨账号锁源表。见 [GuestMergeContract](src/commonTest/kotlin/com/lazynotes/shared/sync/GuestMergeContract.kt)。

```mermaid
sequenceDiagram
    participant GuestDB as 游客业务表 guest
    participant Merge as GuestMergeCoordinator
    participant AcctDB as 账号业务表+队列 u1
    participant Cloud as 同步协调器与云端

    GuestDB-->>Merge: 1. 统计游客笔记数
    Note over GuestDB,AcctDB: 用户点击「确认合并」（单个 SQLite 写事务）
    Merge->>AcctDB: 2a. 复制写入账号 u1 业务表并入队 sync_operations
    Merge->>GuestDB: 2b. 同事务清空游客空间 notes/tags（外键级联清理 note_tags）

    Cloud->>Cloud: 3. 按【流向 1】将账号队列中的迁入笔记上传云端并销账
```

### 6 张表的数据进出与清理速查

| 表名 | 数据写入入口 | 数据读取出口 | 何时删除或清空 |
|---|---|---|---|
| `notes` / `tags` / `note_tags` | 本地操作经 [RoomNoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt)；游客合并单事务迁入；远端拉取经 `applyPullPage` 直写 [NoteDao](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteDao.kt) | [NoteQueries.observeNotes](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteQueries.kt) 与计数流（均按 `space_id` 隔离并 `distinctUntilChanged` 去重） | 用户删除 / 确认合并清空游客源 / 注销账号 `clearAccountSpace` |
| `sync_operations` | 仅 `RoomNoteRepository` 在账号空间本地增删改时同事务写入 | `RoomSyncRepository.listPendingOperations()` 按 `queue_seq` 顺序取出待发载荷 | 云端回执 `acknowledgeOperation(opId)` 精确删除；删除对象时 `purgeUpserts` 清除旧正文；注销清空 |
| `sync_tombstones` | 账号空间本地删笔记/标签时写入，或拉取远端删除记录时写入 | `RoomNoteRepository.insert` 拦截同 ID 复活、`findTombstone` 核对服务端序号 | 持久保留防止离线旧修改复活（仅注销账号 `clearAccountSpace` 时清空） |
| `sync_cursors` | 仅 `applyPullPage` 在整页远端变更落库同事务内 `upsertCursor` | 下次增量拉取前 `loadCursor()` 读取断点 | 注销账号 `clearAccountSpace` 时清空 |
