# v0.3 · 05 共享库分发与双端验收规格

**候选版验收中**　对应 [PRD](../../../PRD.md) L01、A01–A05、B01–B02、[ADR 0006](../../../adr/0006-independent-builds.md)。参见[架构与阶段依赖](../../../architecture/v0.3.md)。

v0.3 内完成[双端 SDK、插件和依赖调整](../../../architecture/v0.3-toolchain.md)。Android 与 shared 导入同一份版本目录，Android 保留固定 Maven 和显式源码联调，iOS 使用 SKIE 生成的 `LazyNotesShared` framework，最低支持 16.0。鸿蒙原生工程与本地读写在 v0.4 验收。

## 验收场景

- 05.A　两套 Wrapper 使用同一版本基线，核对声明与实际解析结果。编译 Android、iOS 真机及模拟器目标，重新生成六表 Room v1，结构和身份哈希与基线一致。验证旧库数据完整且不兼容库拒绝打开。
- 05.B　Swift 6 编译并链接 SKIE 框架，应用只加载一份共享库。首帧可读取当前状态，取消后不再回调，恢复只启动一份订阅。页面级 Store 随模型释放一次，账号 Store 跨页面存活。
- 05.C　应用、框架、原生包和测试目标均兼容 iOS 16.0。深浅色预览使用虚构数据。时间线短列表、键盘伸缩、编辑聚焦、定位高亮与标签弹窗在 16.0 和较新系统行为一致。
- 05.1　记录 shared/API.md 基线与变更。验证 Android 本地 Maven 消费及源码切换，检查同次构建只解析一份共享库，分别使用两个工程的 Wrapper 验证。
- 05.2　在 macOS 验证 Xcode 源码接入及 SKIE XCFramework 的本地 SwiftPM 分发，检查模拟器和真机链接、订阅取消、Room 打开及源码回切。记录限制与采用决定。历史 Swift Export 包仅作对照。
- 05.3　在 Android API 26、iOS 16.0 和较新系统记录构建、设备、主题、升级路径与结果。回归 T01–T06、S01–S02、L01、A01–A05，跨端交换发送方再执行。
- 05.4　核对三工程版本、API、变更日志、README 与独立配置说明。归档脱敏证据、未覆盖项和负责人验收结论。发布标签单独处理。

[实施计划](plan.md) · [执行记录](tasks.md)
