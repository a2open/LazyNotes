# LazyNotesShared 变更记录

## 0.2.0-SNAPSHOT · 开发中

- 共享库版本统一在库模块声明。Android 通过 Composite Build 使用本地项目，iOS 继续使用源码导出。
- 新增标签编辑、管理和检索会话。时间线发送提取标签，失败重试沿用原提交。编辑保留井号原文。标签展示、导航与动画由第四阶段接入。
- 新增 `NoteRow.canEditTags`，仅在已保存且标签 ID 齐全时允许打开编辑器。定位目标被删除后保留缺失提示。
- **调用方变更**　滚动回执由笔记 ID 改为 scrollRequest.sequence，Kotlin 使用 Long，Swift 使用 Int64。重复定位同一笔记时只消费最新请求。见[公开接口](API.md)。
- Room 从 v1 自动升级至 v2，新增 tags、note_tags 和索引，旧笔记保持原文且初始未分类。无降级迁移。见[存储验证记录](../docs/specs/v0.2/02-local-storage/tasks.md)。

## 0.1.0 · 基准提交 3cfc9ef

提供本地文字笔记、共享时间线状态、乐观发送、失败重试及双端预览。
