# LazyNotes v0.2 · 第三阶段 · 共享状态与定位开发任务

[功能规格](spec.md) · [实施计划](plan.md) · [版本架构](../../../architecture/v0.2.md) · [PRD](../../../PRD.md) · [上阶段任务](../02-local-storage/tasks.md)

**状态**　SS01–SS05 已完成。SS06 的平台入口与 Android 回归已完成，待 DBT06 和 macOS Swift Export 验证。

## 开发与验证

- [x] **SS01（DBT03）**　扩展行模型、乐观提交与重试，验证 ST01 及标签改名触发行刷新。
- [x] **SS02（SS01、DBT04）**　接入单条标签编辑和独立管理状态，验证 ST02–ST03。
- [x] **SS03（DBT05）**　实现日期区间与互斥条件转换，固定时区验证 ST06。
- [x] **SS04（SS03、DBT04）**　实现查询观察、预选、清除、失效条件与重试，验证 ST04–ST05。
- [x] **SS05（SS01）**　扩展定位请求和回执，更新两端现有调用点，验证 ST07 和新建滚动回归。
- [ ] **SS06（SS02、SS04、SS05、DBT06）**　接入平台工厂，执行 ST08、共享回归及 Swift Export 检查，更新基线和变更记录。

## 验收记录

基于 `1a73551` 的工作区，Windows x64、JBR 25。公开调用变更见[接口清单](../../../../shared/API.md)和[变更记录](../../../../shared/CHANGELOG.md)。本阶段在共享状态中提供标签、定位和高亮，双端标签渲染、搜索入口及动画由第四阶段接入。

- shared/ 执行 `./gradlew :shared:check :shared:assembleAndroidDeviceTest :shared:compileKotlinIosArm64 --offline` 成功。主机 42 项通过。iOS 两目标 Kotlin 主代码和模拟器测试代码编译通过，Windows 跳过链接与运行。
- Android TV API 30 x86 临时模拟器安装 Gradle 构建的测试 APK，执行 `adb shell am instrument -w com.lazynotes.shared.test/androidx.test.runner.AndroidJUnitRunner`，61 项通过。包含 DB01–DB09、[真实临时库状态联测](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/OrganizationContract.kt)和平台订阅生命周期检查。
- androidApp/ 的 `./gradlew :app:assembleDebug --offline` 成功，安装冷启动后核对首页标题与两行空态。Lint 缺少 graphics-shapes-desktop 1.0.1，联网重试访问 Google Maven 超时。未找到 Android CLI，未渲染 Compose Preview。未覆盖最低系统及手机真机。
- macOS 待运行 `:shared:iosSimulatorArm64Test`、Xcode 构建与 `-checkTimelineStore`，确认 TS13 和 ST08 两条 Swift Export 成功日志。

| 场景 | 提交与环境 | 结果、证据及缺口 |
| --- | --- | --- |
| ST01 | 主机及 API 30 | 纯标签拦截、失败重试复用 ID 与名称、迟到回调和改名刷新通过 |
| ST02 | 主机及 API 30 | 取消、重复保存、失败重试与目标缺失通过 |
| ST03 | 主机及 API 30 | 重名冲突、取消与数量变化再次确认通过 |
| ST04 | 主机及 API 30 | 预选、多选、互斥、重置及标签失效通过 |
| ST05 | 主机及 API 30 | 旧查询迟到、错误重试与关闭回收通过 |
| ST06 | 主机及 API 30 | 跨午夜、时区、自定义同日及逆序通过。主机另覆盖纽约 23 小时和 25 小时日界 |
| ST07 | 主机及 API 30 | 冷加载、重复定位、旧回执、缺失与高亮到期通过 |
| ST08 | API 30 | Android 平台创建、退订、重订和临时库联测通过。iOS 待执行 |
