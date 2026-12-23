# LazyNotes v0.2 · 第四阶段 · 实施计划

**状态**　已实施并验收完成（v0.2.0），详见[任务记录](tasks.md)。依据[双端整理与检索规格](spec.md)。[版本架构](../../../architecture/v0.2.md) · [PRD](../../../PRD.md) · [上阶段任务](../03-shared-state/tasks.md)

## 1　页面与组件

Android 位于 `androidApp/app/src/main/kotlin/com/lazynotes/android/feature/`，iOS 位于 `iosApp/LazyNotes/Features/`。沿用对应端目录大小写与 Route、Screen、组件分层，以下名称为双端拟用主名。

| 功能 | 复用与新增 | 原生职责 |
| --- | --- | --- |
| timeline | TimelineRoute、TimelineScreen、NoteRowItem、NoteBubbleMenu、TimelineList，新增 NoteTagEditor | 路由持有首页，标签换行和点击区域与长按菜单分开。编辑面板独立管理焦点 |
| chatinfo / ChatInfo | ChatInfoScreen | 两个导航事件，无独立业务 Store |
| tags / Tags | TagManagementRoute、TagManagementScreen | 标签数量、改名输入、删除确认、空态与重试 |
| search / Search | SearchRoute、SearchScreen、SearchResultList；两端筛选区均拆分为 SearchKeywordField、SearchDateFilters、SearchTagFilters、SearchTagSheetContent 和 SearchFilterChip | 原生搜索框与日期选择、多选条件、无结果、重置与定位回调 |

两端仅传数据和事件给 UI。复用已有主题和错误提示。为新增及大改组件提供虚构数据的浅深色预览，覆盖空态、超长标签、重名、删除确认、日期无效、无结果和失败态。预览禁止打开正式数据库。

## 2　导航与生命周期

Android 使用 Navigation 3 1.2.2 的 rememberNavBackStack 与 NavDisplay 管理导航，各 Feature 自行注册 `entryProvider` 与路由键，`AppNavigator` 仅封装通用栈原语。首页与二级页面均通过 `ViewModelStoreNavEntryDecorator` 按导航条目作用域持有 ViewModel，检索结果通过 `LocalResultEventBus` 回传 `SelectedNoteResult` 并退回根页，随生命周期收集。iOS 使用 NavigationStack，首次显示创建 @Observable 模型，离开暂停观察，释放时取消 Task 并关闭 Store。检查 Xcode 编译清单。页面切换不重新创建首页，不持久化草稿。

结果点击将笔记 ID 交给首页再退回根页。Android 使用倒序视图与 LazyColumn 的 reverseLayout，最新笔记索引为 0，未满屏时通过 Arrangement.Top 靠上排列。搜索按 ID 查找倒序索引，按实测行高为笔记开头预留上方上下文。iOS 沿用 ScrollPosition 并检查目标出现。首页恢复与行就绪后执行请求，区分发送时行尾对齐与搜索时展示上下文。新请求或离页时取消旧动画。

## 3　离线演示脚本

1. 准备昨日的 A「Bike 路线」、B「Bike 预算」和今日未分类 C「清单」。保留一份 v1 旧库。升级后断网，给 A 加工作、灵感，给 B 加工作，重启。
2. **S01** 搜索 bike，先看到 B、A（B 创建较晚）。选工作、灵感与昨日同日起止日，仅 A。切到今天无结果，清除条件恢复 C、B、A。再选两标签并点 A，检查定位和高亮。
3. **S02** 将工作改名为项目，验证两处气泡、管理计数和筛选名称。确认删除项目，重启后灵感只命中 A，未分类命中 C、B。再核对三条正文。
4. 恢复初始样本，执行 UI01–UI08 的边界场景，避免前一步删除改变下一组预期。

## 4　构建与验收

在 shared/ 运行 `./gradlew :shared:check`，另跑两端真实数据库测试和 iOS 目标编译。在 androidApp/ 运行 `./gradlew :app:assembleDebug :app:lintDebug`，按 Android 工程规则使用 Android CLI 渲染并检查 Compose Preview。macOS 按 [iOS 说明](../../../../iosApp/README.md)运行 Xcode 构建、Swift Export 订阅检查及 SwiftUI 预览。分别记录最低系统与实际设备覆盖。

**交付检查**　UI01–UI08 及 S01、S02 双端验收，归档构建、设备与遗留问题。执行进度见[开发任务](tasks.md)。
