# v0.3 完成度审计

基线为 `5710cb3`。结论为暂缓发布。五份任务表共 27 个复选框，14 个已勾选，13 个未勾选。补验与开发分列，工作量不同，不能按勾选率推算产品完成度。以下保留原始勾选状态，历史验证仅代表记录中的版本和环境。

> 后续进展（2026-12-25）：全部 3 个发布阻断项（真实注销编排与客户端接线、改密弹窗及 `userProfile` 真实云端资料与私有头像持久化、`isSessionReady` 冷启动门控）以及 **阶段 01（4/4）、阶段 02（6/6）、阶段 03（5/5）、阶段 04（8/8）全部 23 项**均已完成并经双端真机实测关闭（详见各阶段 `tasks.md`）。接下来进入 **[阶段 05 共享库分发与双端验收](05-release/tasks.md)**（0/4）。下文保留 `5710cb3` 基线时的原始审计结果。

## 发布阻断项

1. **优先处理模拟注销。** [AccountStore](../../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/account/AccountStore.kt) 默认注入 [模拟注销服务](../../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/profile/AccountExitService.kt)，AndroidAccount 和 IosAccount 均未替换。模拟成功可能让用户误以为云端已删除。本机清理不能证明远端删除。接通前应关闭正式环境入口。按[云函数说明](../../../cloudfunctions/README.md)，删除编排尚未部署。需用测试账号验证邮箱核验、冻结后旧令牌拒绝、业务数据与头像清理、身份删除、失败续跑及本机重启恢复。
2. **补齐改密与资料持久化。** 双端 AccountSecurityScreen 的 onOpenChangePassword 默认空，仅预览提供空操作。AuthStore 的密码输入更新不提供账号改密。两端仍使用 [SimulatedProfileService](../../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/profile/ProfileService.kt)，昵称仅规范化，头像返回本地路径。需验证改密后新旧密码、跨设备资料回读及上传失败保留旧头像。
3. **验证会话边界。** AccountStore.kt 第 117 行说明空状态也可能表示凭据未读完。[Android 入口](../../../androidApp/app/src/main/kotlin/com/lazynotes/android/MainActivity.kt) 和 [iOS 入口](../../../iosApp/LazyNotes/LazyNotesApp.swift) 直接按 sessionKey 挂载与重建，缺少独立就绪信号。应在本机读取结束后显示导航，网络刷新不阻塞启动。游客闪切为静态风险，本次未实机复现。

## 逐项核对

| 范围 | 证据与状态 | 关闭条件 |
| --- | --- | --- |
| [01 输入限制](01-input-limits/tasks.md) 4/4 | 01.1–01.4 已有边界样例、共享校验、提交复核、两端计数和超限预览。历史记录含 Unicode 一致性及交互验收 | 发布时回归 L01 |
| [02 账号](02-account/tasks.md) 0/6 | 02.1 已接注册登录和恢复。历史两账号验证中第二个账号由管理端创建 | 两个真实测试邮箱分别注册，双端登录、轮换、失效、改密及注销二次验证 |
| 02.2 | 部分验证。04 已补充推拉、重放和隔离证据。早期直接从管理端删除账号后旧令牌仍可读，不能据此判断正式冻结路径 | 用实际客户端和部署版本复测冻结后访问、跨账号读写、删除优先与分页，并归档关联证据 |
| 02.3 | 已实现 AccountSession、AndroidSessionVault、IosSessionVault 及对应测试 | 当前构建复验双端冷启动恢复、凭据异常及失效清除 |
| 02.4 / 02.5 / 02.6 | 主页与编辑、退出与注销分流已接入。远端资料和注销仍模拟，启动门控缺失 | 完成上述三个阻断项 |
| [03 本地存储](03-local-storage/tasks.md) 4/5 | 03.1–03.4 有空间隔离、事务、删除、游标与重开库契约。04 的历史迁移测试已由 2a5aa20 移除 | 补验自动切号。A 查询和同步在途时切 B，确认旧订阅取消、缓存清空、迟到结果被忽略，再切 A 核对待发操作 |
| [04 同步](04-sync/tasks.md) 6/8 | 04.1 有游客合并契约，04.2 有串行上传和开发环境联调，04.3 有增量分页。04.4 的时钟与删除顺序有内存事务和 Room 双副本证据。04.5 已接失败与重试 UI | 04.2、04.5 补验双端前后台、断网写入、恢复、手动重试及切号。核对草稿、气泡标记、重复上传与游客合并数量。交换真实发送端复核 A03 |
| [05 发布](05-release/spec.md) 0/4 | 05.1 [API 基线](../../../shared/API.md) 已记未发布增量，仍缺本地 Maven 消费与源码回切证据。05.2 缺 Swift 包分发验证 | 两个 Wrapper 验证单份依赖，macOS 验证 Swift 包、模拟器和真机链接、取消订阅、Room 打开及回切 |
| 05.3 / 05.4 | 未见本版验收归档。Android、iOS、shared 版本均为 0.2.0，根更新日志止于 v0.2.0 | Android API 26 与 iOS 18.x 双主题、升级路径、T01–T06、S01–S02、L01、A01–A05，交换发送端。核对版本、API、README、独立配置、更新日志及负责人结论 |

## 升级风险

[NotesDatabase.kt](../../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/notes/NotesDatabase.kt) 当前为 Room v1，仍开启破坏性重建。缺少迁移路径时升级会清空旧库，包括游客笔记和未上传操作。符合[开发期约定](03-local-storage/spec.md)，正式上架前须锁定 schema、关闭破坏性重建并明确支持的升级路径。历史迁移结果不能作为当前保留数据的证明。

## 本次复测

Windows，进程内使用 JBR 21，Gradle 离线构建。Kotlin daemon 编译失败后自动回退，最终构建成功。按 JUnit XML 与 Node 输出合计 151 项通过，3 项跳过，0 项失败。

- shared 下运行 ./gradlew :shared:testAndroidHostTest --offline --rerun，117 项通过。CloudBaseLiveTest、CloudBasePushLiveTest、CloudBasePullLiveTest 各跳过一项。
- androidApp 下运行 ./gradlew :app:testDebugUnitTest :app:assembleDebug --offline，11 项通过，Debug APK 构建成功。
- 根目录运行 node --test cloudfunctions/test/*.test.js，23 项通过，仅覆盖本地测试。
- 本次未执行真实云端写入、设备交互、macOS 构建或分发切换。双端 UI 仅核对功能接线，未进行性能验收。Android 规则指定的 jetpack-compose-performance 技能在当前环境未找到。
