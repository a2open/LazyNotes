# :shared 模块内部结构与数据流

| 源集 | 职责 |
| --- | --- |
| `commonMain` | 时间线、标签、检索、账号、个人主页状态机，输入规则，Room v1 多空间仓储与同步发件箱逻辑 |
| `androidMain` | Android 数据库路径、Keystore 会话存储、设备 ID、临时头像文件管理与 Store 工厂 |
| `iosMain` | iOS 数据库路径、Keychain 会话存储、设备 ID、临时头像文件管理、日历及 `Ios*` 工厂 |
| `ohosMain` | 鸿蒙数据库路径、[临时头像文件管理](src/ohosMain/kotlin/com/lazynotes/shared/profile/OhosAvatarFileStore.kt)、本地日历、`FlowSubscription` 订阅桥接与 AKInterop 导出入口 |
| `commonTest` | 输入规则、Store 状态机、空间隔离、同步队列、并发回滚与增量拉取契约测试 |
| `androidHostTest` / `androidDeviceTest` | Android JVM 单元测试（含 CloudBase 联调测试）及真机/模拟器 Room 数据库测试 |
| `iosTest` / `ohosTest` | iOS Keychain 与数据库测试；鸿蒙临时头像文件、订阅与 Room 契约测试 |

共享模块对三个原生应用模块零依赖。Room 导出的版本化 schema 位于 `schemas/`。

## 1. 模块协作总览

第一次读代码建议从 [TimelineStore.submit](src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineStore.kt) 开始：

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

### 写入与订阅路径

1. **发送**：首页为新笔记分配 UUID 并先插入待保存临时行，[TimelineWriter](src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineWriter.kt) 调用 `insert(note, pending.names)`；重试直接复用 `PendingNote` 中的原 ID、正文与标签名，不回读草稿。
2. **事务提交**：[RoomNoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt) 按绑定的 [NoteSpace](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteSpace.kt)（`guest` 或 `account:<uid>`）校验输入，在同一 `withWriteTransaction` 写事务内完成业务写入；账号空间同时递增 `local_rev` 并写入 [SyncDao](src/commonMain/kotlin/com/lazynotes/shared/sync/SyncDao.kt) 待同步队列或墓碑表。
3. **响应刷新**：[NoteQueries.observeNotes](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteQueries.kt) 监听业务表变化并按 `space_id` 过滤去重，在同一读事务中装配正文和标签。时间线按创建时间升序，检索按倒序。

### 各页面 Store 协作约定

- [TimelineStore](src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineStore.kt)：维护首页列表、编辑态及 `ScrollRequest` 定位状态；删除目标时结束定位并发布 `MissingNote`。
- [NoteTagEditorStore](src/commonMain/kotlin/com/lazynotes/shared/tags/NoteTagEditorStore.kt)：独立拉取单条笔记标签与全库标签流，打开前需先核对 `NoteRow.canEditTags`。
- [TagManagementStore](src/commonMain/kotlin/com/lazynotes/shared/tags/TagManagementStore.kt)：管理全库改名与删除；删除前校验数量是否变化，发生变化时保留弹窗并刷新计数。
- [SearchStore](src/commonMain/kotlin/com/lazynotes/shared/search/SearchStore.kt)：非空关键词防抖 250 ms（等待与查询共享同一协程任务），通过递增 `generation` 序号丢弃过期结果。

后三个 Store 复用 [TagSession](src/commonMain/kotlin/com/lazynotes/shared/tags/TagSession.kt) 订阅标签与执行写入；完整四端协作契约见 [OrganizationContract](src/commonTest/kotlin/com/lazynotes/shared/notes/OrganizationContract.kt)。

### 检索策略演进边界

当前使用 Room 子串查询与 250 ms 防抖（回归基准见 [SearchScale](src/commonTest/kotlin/com/lazynotes/shared/notes/SearchScale.kt)）。仅当低端目标机在 1,000～10,000 条真实中文长度样本下实测关键词扫描成为主要耗时，且验证全文索引能使慢场景 P95 下降 ≥ 20% 并完全保持中文任意子串、英文大小写、日期、多标签交集与未分类语义一致时，才考虑引入全文索引。

### 按职责定位关键接口

| 修改目标 | 核心入口 | 对应契约测试 |
| --- | --- | --- |
| 笔记增删改、单条换标签 | [NoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteRepository.kt) | [NoteRepositoryContract](src/commonTest/kotlin/com/lazynotes/shared/notes/NoteRepositoryContract.kt)、[TagContract](src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt) |
| 关键词、日期、多标签交集检索 | [NoteSearchRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteSearchRepository.kt) | [TagContract](src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt)、[NoteReadContract](src/commonTest/kotlin/com/lazynotes/shared/notes/NoteReadContract.kt) |
| 全库标签计数、改名、删除 | [TagRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/TagRepository.kt) | [TagContract](src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt) |
| 空间隔离、发件箱队列与同步游标 | [RoomSyncRepository](src/commonMain/kotlin/com/lazynotes/shared/sync/RoomSyncRepository.kt) | [SpaceIsolationContract](src/commonTest/kotlin/com/lazynotes/shared/notes/SpaceIsolationContract.kt)、[SyncQueueContract](src/commonTest/kotlin/com/lazynotes/shared/sync/SyncQueueContract.kt) |

[ProcessNotes](src/commonMain/kotlin/com/lazynotes/shared/notes/NotesDatabase.kt) 统一初始化进程级数据库单例，`RoomNoteRepository`（页面/空间级）与 `RoomSyncRepository`（账号同步级）共用同一数据库实例。

## 2. 空间隔离与同步队列数据流向

本地数据库采用「单库分 `space_id` + 事务发件箱（Transactional Outbox）」模型，迁移基线为 [六表 v1](schemas/com.lazynotes.shared.notes.NotesDatabase/1.json)。关闭破坏性重建：早期单表 v1 与开发版 v2/v5 不自动迁移，打开失败时保留原库文件避免数据丢失。

### 流向 1：本地写入、即时上屏与后台上传销账

```mermaid
sequenceDiagram
    participant UI as TimelineStore
    participant NoteRepo as RoomNoteRepository
    participant BizDB as 业务表 notes/tags/note_tags
    participant QueueDB as 同步表 sync_operations/tombstones
    participant SyncRepo as RoomSyncRepository
    participant Cloud as SyncWorker 与云函数

    UI->>NoteRepo: 1. insert(Note, tagNames)
    Note over NoteRepo,QueueDB: 单 SQLite 写事务（入队异常则业务回滚）
    NoteRepo->>BizDB: 2a. 写笔记与标签关联 (space_id=account:<uid>, local_rev=1)
    NoteRepo->>QueueDB: 2b. SyncPayloadCodec 编码 JSON，追加 PENDING 操作
    BizDB-->>UI: 3. observeNotes 触发，气泡立即上屏

    Note over QueueDB,Cloud: 异步上传销账（游客模式跳过 2b 及以下步骤）
    Cloud->>SyncRepo: 4. observeHead() 唤醒消费者
    SyncRepo->>QueueDB: 5. claimHead() 取队首并置 IN_FLIGHT
    Cloud->>Cloud: 6. 调用 syncPush 云函数
    Cloud->>SyncRepo: 7. 匹配回执后 acknowledgeOperation(opId, serverSeq)
    SyncRepo->>QueueDB: 8. 精确删除已确认操作（后续新修订保留）
```

- [AccountSync](src/commonMain/kotlin/com/lazynotes/shared/account/AccountSync.kt) 在 `Active` 会话内驱动单个 [SyncWorker](src/commonMain/kotlin/com/lazynotes/shared/sync/SyncWorker.kt)，单次请求超时 30 秒，失败按 1～60 秒指数退避。
- **在途连续编辑**：`op-2`（`rev=1`）处于 `IN_FLIGHT` 时用户再次编辑，`edit()` 会将 `local_rev` 升至 `2` 并新入队 `op-3`；`op-2` 的回执只消除 `op-2`。进程重启后通过 `recoverInterruptedOperations()` 将残留 `IN_FLIGHT` 复位回 `PENDING` 并沿用原 `op_id` 幂等重发。
- **永久删除防复活**：`delete(id)` 在同一事务内删除 `notes` 行、写入 `sync_tombstones`、调用 `purgeUpserts` 清除队列中尚未发完的旧正文快照，并追加 `payloadJson = null` 的 `DELETE` 操作。

### 流向 2：远端增量拉取落库

```mermaid
sequenceDiagram
    participant Cloud as CloudBasePull
    participant SyncRepo as RoomSyncRepository
    participant CursorDB as 游标表 sync_cursors
    participant BizDB as 业务表
    participant QueueDB as 队列表
    participant UI as TimelineStore

    Cloud->>SyncRepo: 1. loadCursor() 读取拉取断点
    Cloud->>Cloud: 2. 调用 syncPull 获取变更页与引用标签
    Cloud->>SyncRepo: 3. receivePage(requestCursor, page)
    Note over SyncRepo,BizDB: 单 SQLite 写事务
    SyncRepo->>BizDB: 4a. 落库远端标签/笔记/删除（不写回传队列）
    SyncRepo->>CursorDB: 4b. upsertCursor 推进断点
    Note over QueueDB: 仅清理被远端删除覆盖的本地旧编辑
    BizDB-->>UI: 5. 触发 observeNotes 自动更新界面
```

- 队列清空后由 [CloudBasePull](src/commonMain/kotlin/com/lazynotes/shared/sync/CloudBasePull.kt) 逐页拉取；若本地与远端同时编辑同一笔记，冲突时暂留本地待发内容与原游标，待本地上传成功后再重拉收敛。
- 同名标签按原始 ID 存储并在读取时按比较键合并显示（取同组最小 ID），账号空间本地零引用时隐藏标签而不发永久删除请求（游客空间仍直接清理孤儿标签），详见 [PullTagContract](src/commonTest/kotlin/com/lazynotes/shared/sync/PullTagContract.kt)。

### 流向 3：游客笔记确认合并

```mermaid
sequenceDiagram
    participant GuestDB as 游客空间 guest
    participant Merge as GuestMergeCoordinator
    participant AcctDB as 账号空间与发件箱
    participant Cloud as SyncWorker

    GuestDB-->>Merge: 1. 预览统计游客笔记数
    Note over GuestDB,AcctDB: 用户确认后执行单 SQLite 写事务
    Merge->>AcctDB: 2a. 复核会话代次与邮箱，生成新 ID 迁入并入队
    Merge->>GuestDB: 2b. 同事务清空 guest 空间（外键级联清理关联）
    Cloud->>Cloud: 3. 按流向 1 异步上传迁入记录
```

[GuestMergeCoordinator](src/commonMain/kotlin/com/lazynotes/shared/sync/GuestMergeCoordinator.kt) 确认时重新读取游客空间全部有效笔记，若含不合规内容则整笔回滚并要求先修正；详见 [GuestMergeContract](src/commonTest/kotlin/com/lazynotes/shared/sync/GuestMergeContract.kt)。

### 6 张本地表速查

| 表名 | 写入入口 | 读取出口 | 清理时机 |
| --- | --- | --- | --- |
| `notes` / `tags` / `note_tags` | `RoomNoteRepository`、游客合并事务、`RemotePageWriter` | `NoteQueries.observeNotes` 与统计流 | 用户删除、合并清空 `guest`、注销 `clearAccountSpace` |
| `sync_operations` | `RoomNoteRepository`（账号空间写事务）与游客合并 | `RoomSyncRepository.listPendingOperations()` | 收到匹配回执 `acknowledgeOperation`；删除对象 `purgeUpserts`；注销清空 |
| `sync_tombstones` | 账号空间删笔记/标签，或拉取远端删除记录 | `RoomNoteRepository.insert` 防复活校验、`findTombstone` | 持久保留防止离线旧编辑复活，仅注销清空 |
| `sync_cursors` | `applyPullPage` 同事务更新 `upsertCursor` | 拉取前 `loadCursor()` | 服务端返回 `RESET` 时清除游标；注销清空 |
