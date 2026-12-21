# LazyNotes v0.2 · 第二阶段 · 实施计划

**状态**　已实施，设备覆盖见[验收记录](tasks.md)。依据[标签存储与组合查询规格](spec.md)。[版本架构](../../../architecture/v0.2.md) · [PRD](../../../PRD.md) · [上阶段任务](../01-foundation/tasks.md)

## 1　迁移与连接

修改 commonMain 的 `notes/NotesDatabase.kt`，在 NotesDatabase 声明 1 → 2 的 AutoMigration，由 Room 根据导出的 v1 结构生成并注册迁移，沿用 lazynotes.db、BundledSQLiteDriver 和后台调度。保持 ProcessNotes 的单实例与失败后可重试语义。按职责为标签和查询提供窄接口，共用同一连接与事务边界。

| 表 | 键与索引 | 约束 |
| --- | --- | --- |
| notes | 沿用 v1 的 id 唯一索引与创建时间、local_seq 索引 | 不改表、不扫描旧正文提取标签 |
| tags | id 为 TEXT UUID 主键，name 为非空显示名，name_key 为非空 TEXT，建唯一索引 | 按共享规则校验，名称可改 |
| note_tags | (note_id, tag_id) 联合主键，另建 (tag_id, note_id) 索引 | 分别引用 notes.id、tags.id，删除级联。position 为非空整数，按输入顺序写入 |

新建表和索引后核对 Room 导出的 v2 JSON，保留 v1。验证两端外键实际生效，迁移失败报告读错并保留旧库，禁止破坏性回退。

## 2　写入与观察

扩展 NoteRepository 和 RoomNoteRepository。新建或替换时在事务中区分已有 ID 与用户输入的新名称。删除关系后清理零关联项，替换完成后再清理，避免误删复用项。新名称按共享层生成的 name_key 查找并复用 ID。改名同步更新 name 与 name_key，排除自身 ID 后检查冲突，依赖唯一约束兜底。删除确认按 ID 在同一写事务复核影响数量。管理列表聚合关联数，不持久化计数。

时间线升序、搜索倒序。每次刷新在同一读事务内先读取命中的笔记，再按位置装配标签。全量读取直接扫描关联表，未分类跳过标签查询，其他筛选按每批最多 900 个笔记 ID 查询标签。每条正文只解码一次，避免长正文随标签数量重复分配。观察覆盖三张表，确保只改名称也能刷新。保持 v0.1 仓储直接写入含井号正文的测试语义。

## 3　查询与测试

- 关键词去首尾空白，空串不限。用绑定参数与 `instr(lower(body), lower(:keyword))` 匹配英文大小写及字面子串。仅搜索正文。
- 日期由共享层转换为毫秒半开区间，使用创建时间索引。无标签条件直接放行，未分类用 NOT EXISTS。多选先去重，按命中所选 ID 的关系分组，计数等于所选数量才入选。空集独立处理。先筛笔记 ID 再取全部标签。
- 扩展 commonTest 的 NoteRepositoryContract，复用 androidDeviceTest、iosTest 临时库入口。使用 v1 导出结构与真实历史样本分别验证迁移。核对新装、升级、重开、外键及失败回滚。
- 用 1,000 和 10,000 条虚构记录检查查询计划、首批结果耗时与取消时延，记录设备与数据分布。根据测量再决定是否需要全文索引或分页。

**交付检查**　DB01–DB09 在两端真实 Room 文件上通过，v1 保留、v2 导出并核对。执行进度见[开发任务](tasks.md)。
