# LazyNotesShared

当前目录是独立 Gradle 构建。子目录 shared/ 对应 :shared 库，Android 通过 com.lazynotes:shared 引用，Android 最低 API 26，iOS 18.0 起通过 Swift Export 导出 LazyNotesShared 模块。

[共享入口](shared/src/commonMain/kotlin/com/lazynotes/shared/TimelinePreview.kt) 只在内存里创建一条虚构笔记。[契约测试](shared/src/commonTest/kotlin/com/lazynotes/shared/TimelinePreviewTest.kt) 验证默认标题、固定 ID、非空正文和重复调用的一致性。

使用 JDK 25 与完整 Xcode，在本目录执行：

```sh
./gradlew :shared:check
./gradlew :shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinIosArm64
```

上述任务只验证共享代码。Swift Export 由 [Xcode 构建](../iosApp/README.md)触发。第一阶段仅验证互操作。后续接入 Room、业务状态和 Swift 订阅适配时，将用真实数据流替换样例。

[共享库职责](shared/README.md) · [数据流与测试](../docs/architecture/v0.1.md)
