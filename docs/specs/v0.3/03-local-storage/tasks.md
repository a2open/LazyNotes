# v0.3 · 03 空间隔离与持久化队列任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [x] 03.1　冻结六表 Room v1，验证兼容库重开和不兼容开发库打开失败后保留原数据
- [x] 03.2　按空间约束笔记、标签唯一键、关联、统计、搜索和定位
- [x] 03.3　扩展 RoomNoteRepository 的事务边界，账号写入同时登记操作与本地修订号
- [x] 03.4　持久化删除标记、操作状态和拉取游标

- [x] 会话接入后补验 03.4 的自动切换行为，包括撤销旧订阅、清空缓存及忽略旧结果。当前存储层仅验证显式取消订阅。

## 验证记录

### 六表 v1 基线

Windows、Android 11（API 30）模拟器。移除破坏性重建前，开发版 v2、v5 两项保留测试均失败。移除后，[共享契约](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/NoteRepositoryContract.kt) 验证了单表 v1 的笔记与结构标识、v2 的笔记与标签关联、v5 的游客笔记与账号待发快照在打开失败后均可读，三个库的版本号均未改变。共享层设备测试 176/176 通过。2026-12-26 在 macOS 上使用 Android API 36 与 iOS 27 模拟器复验，三项保留测试均通过。详见 [05.3 双端回归](../05-release/tasks.md#053-双端回归)。

### 历史开发版记录

2026-12-24，macOS、JBR 25、Xcode 27（方案 B：单库多空间 + 开发期 `fallbackToDestructiveMigration` 重置建库）：

- **03.1 Schema 与重置重建**：导出 Room v3 schema [3.json](https://github.com/a2open/LazyNotes/blob/eaf243ce01805cfc2afe15135e19ea57391c262c/shared/shared/schemas/com.lazynotes.shared.notes.NotesDatabase/3.json)（8 张表：`notes`、`tags`、`note_tags`、`sync_operations`、`sync_tombstones`、`merge_batches`、`merge_items`、`sync_cursors`）。验证手工旧 v1 库及历史样本 `notes-v1-3cfc9ef.db` 打开后均干净重建为 v3，全部 8 张表就绪且重开库持久化正常。
- **03.2 空间隔离**：新增 `NoteSpace`（`guest` / `account:<uid>`），`notes`/`tags`/`note_tags` 全部加 `space_id` 复合索引与复合外键。`SpaceIsolationContract` 验证游客、账号 A、账号 B 在同库中共存同名标签、相同笔记 ID 与相同关键词时，时间线、标签管理、空间统计、检索、跨空间改删拒绝、调用生产清理事务后仅目标空间的笔记、标签、队列、删除标记、合并批次及游标被移除，显式取消的订阅不再接收更新。
- **03.3 事务边界与入队**：`RoomNoteRepository` 按空间绑定，账号新增/编辑/改标签/删除/改名标签/删标签均在 `withWriteTransaction` 中同步登记 `sync_operations` 并递增 `local_rev`；游客换标签递增源修订号并保留展示时间，游客写入零同步表记录。`SyncQueueContract.transactionalSyncQueue` 验证写入后入队前触发器故障整笔回滚、删除写入 `sync_tombstones` 并清除队列旧正文 `UPSERT`、已删记录不可复活。
- **03.4 同步持久化与恢复**：新增 `RoomSyncRepository`，`SyncQueueContract.syncPersistenceAndRecovery` 验证重启后 `IN_FLIGHT` 复位 `PENDING` 沿用原 `op_id`、旧回执不清除同对象更高修订的后续修改、确认删除回写 `server_seq`、游客合并批次持久化、跨账号源锁定、拒绝跨账号读取和确认批次、未全部确认时保留恢复入口、整页拉取与游标推进同事务（中途异常全量回滚，远端写入不重新入队）。
- **双端执行结果**：
  - 共享层 `:shared:testAndroidHostTest` 全量通过；`:shared:connectedAndroidDeviceTest` 在 `medium_phone`（Android 16 AVD）120/120 通过（含 `AndroidNotesTest` 23 项）；`:shared:iosSimulatorArm64Test --tests "com.lazynotes.shared.notes.IosNotesTest"` 22/22 通过（含 10,000 条检索规模测试）。
  - Android `:app:assembleDebug` 与 `:app:testDebugUnitTest` 通过；iOS `xcodebuild` 模拟器 Debug 构建通过。
- **03.4 双端实机自动切换补验（2026-12-25）**：在小米 `M2102K1C`（Android 14）与 `iPhone 11 Pro`（iOS 18.1.1）通过真实会话退出、切换账号 A/B 及注销临时账号 B 复核：切号与退出时 `sessionKey` 变更立即重建导航与页面作用域，输入框未发草稿、列表与标签订阅干净释放，A/B 双账号及游客空间数据互不串号；注销账号 B 后白盒核对 iOS `lazynotes.db` 确认仅清空账号 B 空间，账号 A 数据完好无损。
