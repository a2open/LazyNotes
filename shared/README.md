# LazyNotesShared

[公开接口与复核步骤](API.md) · [版本变更](CHANGELOG.md) · [v0.2 第一阶段验证](../docs/specs/v0.2/01-foundation/tasks.md)

当前目录是独立 Gradle 构建。子目录 shared/ 对应 :shared 库，Android 通过 com.lazynotes:shared 引用，Android 最低 API 26，iOS 18.0 起通过 Swift Export 导出 LazyNotesShared 模块。

[预览入口](shared/src/commonMain/kotlin/com/lazynotes/shared/TimelinePreview.kt) 只在内存里创建一条虚构笔记。[契约测试](shared/src/commonTest/kotlin/com/lazynotes/shared/TimelinePreviewTest.kt) 验证默认标题、固定 ID、非空正文和重复调用的一致性。

使用 JDK 25 与完整 Xcode，在本目录执行：

```sh
./gradlew :shared:check
./gradlew :shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinIosArm64
```

上述任务只验证共享代码。Swift Export 由 [Xcode 构建](../iosApp/README.md)触发。首页已接入真实笔记仓储。v0.2 第二阶段已实现标签存储和检索，页面接入见[阶段规划](../docs/architecture/v0.2.md)。

[从一条笔记读懂共享层](shared/README.md#从一条笔记读懂代码) · [时间线数据流与测试](../docs/architecture/v0.1.md)

## 时间线状态

每个首页在主线程创建并持有一个 [TimelineStore](shared/src/commonMain/kotlin/com/lazynotes/shared/timeline/TimelineStore.kt)。时间线类型位于 `com.lazynotes.shared.timeline` 包，Swift Export 将其导出到 `timeline` 命名空间。

- Android 通过 `createTimelineStore(context, viewModelScope)` 创建，按生命周期收集只读 `store.state`。页面停止时取消收集，持有者释放时关闭 Store。
- Swift 通过 `timeline.IosTimeline.shared.create()` 创建，使用 Swift Export 导出的 `store.state.value` 读取初始快照，并在 `@MainActor` `Task` 中通过 `store.state.asAsyncSequence()` 收集更新（弱捕获模型）。页面离开时取消 `Task`，模型释放时调用 Store 的 `close()` 并取消收集任务（`StateFlow` 不会随 `close()` 自动结束）。
- 前台跨午夜由 Store 定时刷新。应用回到前台或系统时区变化时，平台需调用 `refreshTime()`。定位完成后将本次 `scrollRequest.sequence` 传给 `acknowledgeScroll`。中断时用 `cancelScroll(sequence)` 结束请求。

[v0.2 共享状态与定位](../docs/specs/v0.2/03-shared-state/tasks.md) · [v0.1 第三阶段测试与验收](../docs/specs/v0.1/03-timeline-store/tasks.md)
