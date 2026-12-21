# LazyNotes v0.2 · 第一阶段 · 共享库基线与输入规则开发任务

[功能规格](spec.md) · [实施计划](plan.md) · [版本架构](../../../architecture/v0.2.md) · [PRD](../../../PRD.md)

**状态**　已完成本阶段开发及 Windows 可执行验证。已核对 Swift Export 实际生成接口，模拟器执行待验证。括号内为前置任务。

## 开发与验证

- [x] **BL01（无）**　盘点 shared 版本配置、导出范围及双端调用点，记录基准提交和可复现环境。
- [x] **BL02（BL01）**　建立版本来源、接口清单与变更记录，完成 F04 的无变化及签名变化对照。
- [x] **BL03（无）**　六项决定已同步。提取时保留首次拼写，采用规格中的标点和空白规则。已有名称展示、改名、自定义日期和返回行为仍为后续阶段建议。
- [x] **BL04（BL03）**　先写 F01–F03，覆盖多行原文与纯标签输入，再实现共享解析及名称校验。
- [x] **BL05（BL02、BL04）**　运行共享规则与既有回归，复核 Android 和 Swift 调用面，登记基线与未覆盖项。

## 验收记录

基准提交 `3cfc9ef`，候选为本地 0.2.0-SNAPSHOT。Windows x64，JBR 25.0.4.1。见[接口基线和复核命令](../../../../shared/API.md)、[变更记录](../../../../shared/CHANGELOG.md)和[标签测试](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/tags/TagParserTest.kt)。

- shared/ 执行 `./gradlew :shared:check :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64 --offline` 成功。Android 主机测试 34 项通过（原 30 项及新增 4 项）。iOS 两目标 Kotlin 编译通过，模拟器测试仅编译，Windows 跳过链接和运行。
- androidApp/ 执行 `./gradlew :app:assembleDebug --offline` 成功。已核对两端 TimelineViewModel 与 iOS 订阅检查源码。macOS 仍需核对生成接口、运行模拟器测试及 `-checkTimelineStore`。

| 场景 | 提交与环境 | 结果、证据及缺口 |
| --- | --- | --- |
| F01 | Android 主机 | 通过。首次拼写、顺序、连续标签和跨大小写去重 |
| F02 | Android 主机 | 通过。C#、连续井号、标点、缩进及换行 |
| F03 | Android 主机 | 通过。空白、纯标签、非法手动名称和非英文大小写 |
| F04 | JDK 25、Kotlin 2.5.0 | 11 个 JVM 类型前后输出一致。隔离副本将 submit 改为 submitProbe 后仅对应签名变化，定位到两端 TimelineViewModel。Swift 生成签名已核对，见下文 |

### 2026-12-21 macOS 复核（5d0f686）

以 Kotlin 2.5.0 独立导出 iOS Simulator arm64 的 LazyNotesShared。已核对时间线、标签与搜索工厂、四个 StateFlow 及数组和整数类型，详见[接口清单](../../../../shared/API.md)。Swift 6 对实际生成模块和订阅调用点的类型检查通过。

Gradle 守护进程创建套接字受限，Xcode 的共享层构建脚本未完成。CoreSimulatorService 拒绝连接。可从仓库根目录执行 [iOS 验证脚本](../../../../iosApp/verify-ios.py) 完成运行检查。
