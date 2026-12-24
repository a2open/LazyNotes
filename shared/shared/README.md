# :shared 模块

| 源集 | 当前职责 |
|---|---|
| commonMain | 时间线状态、账号与个人主页、笔记与标签管理、组合检索、标签解析及 Room v3 多空间与同步持久化 |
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
2. **写入**　[RoomNoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt) 按绑定的 [NoteSpace](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteSpace.kt)（`guest` 或 `account:<uid>`）校验输入，并在同一个 `withWriteTransaction` 写事务内完成笔记与标签关联更新；若属于账号空间，同事务递增 `local_rev` 并写入 [SyncDao](src/commonMain/kotlin/com/lazynotes/shared/notes/SyncDao.kt) 待发队列或删除标记。任一步写入失败，整次回滚。
3. **刷新**　[NoteQueries.observeNotes](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteQueries.kt) 监听三张业务表并按 `space_id` 过滤与去重。每次在同一读事务内读取正文和标签，按笔记 ID 装配。时间线升序，检索倒序。首页收到已提交列表后按 ID 与待保存行合并。

### 页面状态如何协作

- [TimelineStore](src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineStore.kt) 持有首页状态。搜索定位按请求序号回执，旧回执不能结束新定位。目标删除时结束定位并提示缺失。
- [NoteTagEditorStore](src/commonMain/kotlin/com/lazynotes/shared/tags/NoteTagEditorStore.kt) 只保存单条笔记的临时选择。写入成功可能先于标签 ID 回传，打开前检查最新行的 `canEditTags`。
- [TagManagementStore](src/commonMain/kotlin/com/lazynotes/shared/tags/TagManagementStore.kt) 管理全库改名和删除。确认数量以用户看到的值为准，变化后再次确认。
- [SearchStore](src/commonMain/kotlin/com/lazynotes/shared/search/SearchStore.kt) 管理条件和结果。非空关键词防抖 250 毫秒，等待与查询共用同一个协程任务。切换条件时取消旧查询，发布前再核对请求序号，防止旧结果覆盖新输入。

后三个 Store 各自持有一个 [TagSession](src/commonMain/kotlin/com/lazynotes/shared/tags/TagSession.kt)，关闭页面时取消本页任务。可从[真实临时库联测](src/commonTest/kotlin/com/lazynotes/shared/notes/OrganizationContract.kt)跟读四个 Store 的协作过程。

### 修改功能时先看哪个接口

| 要改的行为 | 入口 | 可对照的测试 |
|---|---|---|
| 发送、编辑、删除、给单条笔记换标签 | [NoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteRepository.kt) | [基础读写](src/commonTest/kotlin/com/lazynotes/shared/notes/NoteRepositoryContract.kt)、[标签替换](src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt) |
| 关键词、日期、多个标签取交集 | [NoteSearchRepository 和 NoteQuery](src/commonMain/kotlin/com/lazynotes/shared/notes/NoteSearchRepository.kt) | [组合检索](src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt)、[正文读取次数](src/commonTest/kotlin/com/lazynotes/shared/notes/NoteReadContract.kt) |
| 全库标签计数、改名、确认删除 | [TagRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/TagRepository.kt) | [冲突与回滚](src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt) |
| 空间隔离、待同步队列、合并批次与游标 | [RoomSyncRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/RoomSyncRepository.kt) | [空间隔离](src/commonTest/kotlin/com/lazynotes/shared/notes/SpaceIsolationContract.kt)、[同步持久化](src/commonTest/kotlin/com/lazynotes/shared/notes/SyncQueueContract.kt) |

业务读取与写入接口由按空间绑定的 [RoomNoteRepository](src/commonMain/kotlin/com/lazynotes/shared/notes/RoomNoteRepository.kt) 实现，[ProcessNotes](src/commonMain/kotlin/com/lazynotes/shared/notes/NotesDatabase.kt) 负责初始化单库并按空间复用仓储。页面只依赖所需接口，不各自打开数据库。

### 新建时传名称，读取后用 ID

以「骑行 #户外 #运动 #户外」为例，首页在新建分支调用 [parseNewNote](src/commonMain/kotlin/com/lazynotes/shared/tags/TagParser.kt)，得到正文「骑行」和有序名称「户外、运动」。写入时调用 `insert(note, tagNames)`，此时 `note.tags` 必须为空。编辑正文和升级旧库都跳过解析。

保存后，[tags 和 note_tags](src/commonMain/kotlin/com/lazynotes/shared/notes/TagEntity.kt) 分别保存标签身份和笔记关联。已有标签用 `TagChoice.Existing(id)`，新名称用 `TagChoice.New(name)`。移除单条笔记的标签用 `replaceTags`，传空列表即未分类。全局删除用 `deleteTag`，先复核关联数量，保留正文。
