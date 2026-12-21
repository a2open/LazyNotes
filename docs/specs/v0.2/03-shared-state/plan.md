# LazyNotes v0.2 · 第三阶段 · 实施计划

**状态**　已实施，验收缺口见[任务记录](tasks.md)。依据[共享状态与定位规格](spec.md)。[版本架构](../../../architecture/v0.2.md) · [PRD](../../../PRD.md) · [上阶段任务](../02-local-storage/tasks.md)

## 1　时间线接入

- 扩展 `timeline/TimelineState.kt` 的 NoteRow，已提交行带稳定标签 ID 与名称，待写行仅展示名称。TimelineRows 的行复用判断纳入标签变化，仍支持 sharesRowsWith。
- 在 TimelineStore 新建分支接入解析。PendingInserts 保存本次解析结果，TimelineWriter 负责原子写入，沿用现有进度延迟和失败重试。正文编辑沿用现有接口，不从展示文本反解析。
- 标签选择只保留目标 ID、临时选择及写入状态。打开时观察可选标签，关闭时取消观察。NoteTagEditorStore 与 TagManagementStore 共用 TagSession 管理观察与写入，基于最新快照发布，避免新建完整首页副本。

## 2　独立页面状态

commonMain 的 `tags/TagManagementStore` 管理列表、改名输入与删除确认。`search/SearchStore` 持有查询条件、加载、结果与错误。条件采用不限、未分类、非空 ID 集合三种模式。按最新条件切换数据库 Flow，取消旧任务并校验请求序号。条件改变后不展示旧条件结果。同条件刷新失败保留可识别的上次结果。

复用 TimelineClock 中可共享的时钟与时区能力。近 N 天从今天往前 N−1 个日历日算起，结束于明天起点之前。自定义取起日开始至止日次日开始，不能用固定 24 小时相加。输入不完整或逆序时保留上次有效查询并提示。前台恢复、跨午夜、时区改变时重新求界限。

## 3　定位、生命周期与互操作

扩展现有 scrollTargetId 与 acknowledgeScroll 契约，附加请求序号和来源。用户选择覆盖尚未消费的初始定位和旧发送请求。加载中等待，成功读取后确认目标是否存在。原生只对当前请求回执，超时或中断可退出等待。搜索高亮与 editingId 分开，切换目标时取消旧高亮。

平台工厂沿用 AndroidTimeline 与 IosTimeline 的注入方式。主线程接收事件与发布状态，数据库后台执行。退出会话关闭对应 Store，原生取消自身收集。Swift 侧验证列表转换、可空参数与异步订阅，公共 API 改动同步更新基线和迁移说明。

## 4　验证策略

commonTest 使用可控仓储、虚拟时钟、可延迟返回的查询与写入，检查 ST01–ST07。通过 Android 与 Swift Export 实际调用验证 ST08，保留原有时间线测试及订阅检查。

**交付检查**　ST01–ST08 通过，原首页回归通过，两个客户端可消费新契约。执行进度见[开发任务](tasks.md)。
