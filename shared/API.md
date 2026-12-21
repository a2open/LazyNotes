# LazyNotesShared 公开 API 基线

基准为 `3cfc9ef`（0.1.0）。0.2.0-SNAPSHOT 第一阶段沿用此调用面。版本由 [库模块](shared/build.gradle.kts) 声明。以下手工清单覆盖公开业务接口，排除内部构造器、Room 类型与编译器合成成员。

## Kotlin

根包 `com.lazynotes.shared` 中，`TimelinePreview.snapshot(): TimelineSnapshot` 返回只读的 `title: String`、`noteId: String`、`text: String`。其余位于子包 `timeline`。

```kotlin
// androidMain
fun createTimelineStore(context: Context, parent: CoroutineScope, replaceDraft: (String) -> Unit): TimelineStore
// iosMain
IosTimeline.create(replaceDraft: (String) -> Unit): TimelineStore

// TimelineStore，以下操作均返回 Unit
val state: StateFlow<TimelineState>
val snapshot: TimelineState
fun submit(text: String)
fun retrySave(id: String)
fun requestEdit(id: String, hasDraft: Boolean)
fun cancelEdit()
fun requestDelete(id: String)
fun confirm()
fun dismiss()
fun retryRead()
fun acknowledgeScroll(id: String)
fun refreshTime()
fun close()
```

| 只读类型 | 字段或方法 |
| --- | --- |
| TimelineState | rows: List<NoteRow>、loading: Boolean、editingId: String?、writing: Boolean、confirmation: Confirmation?、scrollTargetId: String?、error: TimelineError?、title: String、canWrite: Boolean、isEmpty: Boolean、sharesRowsWith(previous: TimelineState): Boolean |
| NoteRow | id: String、body: String、createdAtMs: Long、timeLabel: String?、saveStatus: SaveStatus、canShowMenu: Boolean |
| Confirmation | kind: ConfirmationKind、id: String |
| ConfirmationKind | DiscardInput、Delete |
| SaveStatus | Pending、Saving、Saved、Failed |
| TimelineError | ReadFailed、WriteFailed、MissingNote |
| TimelinePreviewFixtures | empty()、populated()、savingAndFailed()、editing()、readFailed()、deleteConfirmation()、discardConfirmation() 均返回 TimelineState |

## Swift Export 调用面

模块 LazyNotesShared 去掉 Kotlin 根包前缀。以下按 [iOS 调用点](../iosApp/LazyNotes/Features/Timeline/TimelineViewModel.swift)核对，未在 Windows 生成 Swift 接口。以 Xcode 构建产物复核精确签名及未使用成员。

- `timeline.IosTimeline.shared.create(replaceDraft: (String) -> Void)` 返回 `timeline.TimelineStore`。通过 `store.state.value` 读取 `timeline.TimelineState`，通过 `store.state.asAsyncSequence()` 观察。行转换为 `[timeline.NoteRow]`，按 `sharesRowsWith(previous:)` 复用。
- 写操作为 `submit(text: String)`、`retrySave(id: String)`、`requestEdit(id: String, hasDraft: Bool)`、`requestDelete(id: String)`、`acknowledgeScroll(id: String)`，无参操作沿用上表名称，返回 Void。可空的编辑 ID、滚动 ID、时间文字、确认与错误按可选值处理。预览由 `timeline.TimelinePreviewFixtures.shared` 调用。
- 两端在主线程创建和操作，页面释放时取消收集并 close。Android 由父作用域管理，iOS 由主执行器上的模型持有。close 不自动结束 StateFlow 收集。

## 复核步骤

在 shared/ 使用 JDK 25、Gradle Wrapper 9.7.1、Kotlin 2.5.0、AGP 9.5.3。分别在基准与候选版本执行 `./gradlew :shared:compileAndroidMain`，用同一 JDK 在 PowerShell 中输出以下清单。用 Compare-Object 比较两次输出。javap 只辅助检查 JVM 签名，需另核对源码中新类型、参数名、可空性与平台入口。

```powershell
$classes='TimelinePreview','TimelineSnapshot','timeline.AndroidTimelineKt','timeline.TimelineStore','timeline.TimelineState','timeline.NoteRow','timeline.TimelinePreviewFixtures','timeline.TimelineError','timeline.ConfirmationKind','timeline.Confirmation','timeline.SaveStatus' | ForEach-Object {"com.lazynotes.shared.$_"}
& "$env:JAVA_HOME/bin/javap" -public -classpath shared/build/classes/kotlin/android/main $classes
```

修改接口时同步更新本页、[变更记录](CHANGELOG.md)和两端调用。Android 在 androidApp/ 执行 `./gradlew :app:assembleDebug`。macOS 按 [iOS 构建说明](../iosApp/README.md)构建，检查生成的 LazyNotesShared 接口和 `-checkTimelineStore` 订阅检查结果。
