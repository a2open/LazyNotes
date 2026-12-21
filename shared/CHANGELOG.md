# LazyNotesShared 变更记录

## 0.2.0-SNAPSHOT · 开发中

- 共享库版本统一在库模块声明。Android 通过 Composite Build 使用本地项目，iOS 继续使用源码导出。
- 内部新增标签解析、名称校验、标签管理与组合查询。公开接口与 [0.1.0 基线](API.md) 相同，尚未接入页面。
- Room 从 v1 自动升级至 v2，新增 tags、note_tags 和索引，旧笔记保持原文且初始未分类。无降级迁移。见[存储验证记录](../docs/specs/v0.2/02-local-storage/tasks.md)。

## 0.1.0 · 基准提交 3cfc9ef

提供本地文字笔记、共享时间线状态、乐观发送、失败重试及双端预览。
