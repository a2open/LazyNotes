# v0.3 · 05 共享库分发与双端验收任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [x] **发布前 P0**　核对 [04.6 同步失败隔离](../04-sync/tasks.md#046-同步失败隔离) 全部完成，归档 L01、A02 的校验对照结果及 Android、iOS 互换发送方的恢复记录。未通过不得发布 v0.3。
- [x] 05.A 预研　在隔离副本验证统一版本目录、Android 两种构建、两种 iOS Kotlin 目标和 Room schema。记录 [SKIE 与 CPF 的兼容性限制](../../../architecture/v0.3-toolchain.md)。
- [ ] 05.A　在正式工程迁移版本目录，调整 SDK、插件、依赖与 Kotlin 解构语法，锁定两套 Wrapper，复验依赖图、主机测试、旧库读写与不兼容库保护。
- [ ] 05.B　在 Mac 切换 SKIE 与 Xcode 脚本，迁移 Swift 类型、StateFlow 订阅及自检，复验 TS13、ST08、AT01。核对 Swift 6 Debug 和 Release。
- [ ] 05.C　最低系统改至 iOS 16.0，迁移模型、滚动与监听 API，更新开发规则和深浅色预览，验证短列表、输入法、标签弹窗和搜索定位。
- [ ] 05.1　在新基线重验 Android 独立 Maven 消费与源码切换，更新 shared/API.md。
- [ ] 05.2　在新基线验证 SKIE framework、SwiftPM 导入、模拟器和真机链接、订阅取消、Room 打开及源码回切。
- [ ] 05.3　在 Android API 26、iOS 16.0 和较新系统记录构建、设备、主题、升级路径与结果
- [ ] 05.4　核对三工程版本、API、变更日志、README 与独立配置说明

## 迁移前的验证记录

以下 05.1 和 05.2 已在原候选版通过。保留原始结果以便对照，新版本须另行验收。

### 05.1 Android 独立消费

2026-12-26，Windows，基于 `e4cb374` 加入 `AccountStore.requestNoteSync()`。从当前共享源码发布本地 0.3.0 元数据与 AAR。在没有 shared 源码的 Android 副本指定本地 Maven 仓库，随后回到原工程显式切回源码。两次离线 Debug 构建和重复类检查均通过，应用单元测试各 11/11 通过。`dependencyInsight` 分别确认 `shared-android:0.3.0` 与 `project :shared:shared`，未混用。工具链调整后仍须复验。

2026-12-26，macOS arm64，基于 `eaf243c` 的 0.3.0 候选工作区。两套 Wrapper 均为 Gradle 9.7.1。共享工程发布根元数据与 Android AAR，应用工程分别执行 `:app:dependencyInsight --configuration debugRuntimeClasspath --dependency com.lazynotes:shared`、Debug 构建和 JVM 测试。

- 默认模式只解析 `com.lazynotes:shared:0.3.0` 的 Android 变体 `shared-android:0.3.0`。将应用单独复制到无共享源码的目录，指定本地仓库并离线构建 Debug、uiTest 和测试 APK，116 个任务执行成功，应用 JVM 11 项通过。
- 使用 `-PuseSharedSource=true` 后同一依赖替换为 `project :shared:shared`，仅源码参与构建。两个模式均通过重复类检查。详见[构建步骤](../../../../androidApp/README.md)和[接口基线](../../../../shared/API.md)。

### 05.2 SwiftPM 可行性

- 使用同一源码分别构建两种 arm64 Debug 目标，提取 Swift 桥接源码与头文件，并将 Kotlin 原生静态库封装为 XCFramework。生成包约 149 MiB。第一次构建因协程桥使用 Mutex 失败，明确声明最低 iOS 18 后通过。
- 在无 shared 工程的副本移除脚本阶段，只导入本地包产品。iPhone 17 模拟器（iOS 27.0，全新安装）及 iPhone 11 Pro（iOS 18.1.1，原应用数据库已为 v5）均成功编译、链接并运行。切回源码构建再执行，两种模式均输出 TS13、ST08、AT01 成功标记。覆盖 Room 打开、重复取消与恢复订阅、检索与认证桥。真机自检模式持续等待，取得标记后控制台按 18 秒超时结束，已恢复正常启动。
- 采用决定为保留源码模式作为默认入口。[本地包](../../../../iosApp/README.md#本地-swiftpm-实验)可供独立联调，依赖 Kotlin 中间产物布局，未验证 Release、跨工具链分发或远程签名。Nuke 和应用资源仍由客户端管理。

### 05.3 重置前的设备与升级验证

- Android API 36 独立模拟器首次启动测试进程中断，重跑 UI 45/45，含认证、导航、个人主页、标签、检索、时间线与缓存。共享层 Android 设备测试 174/174。小米 Android 14 拒绝安装测试 APK。SDK 仅有 API 36，Google 仓库域名解析失败，API 26 尚未覆盖。
- iOS 模拟器共享测试 172/172。临时模拟器先以浅色默认设置打开新库，再用 v2 导出 schema 建立 1 条笔记、1 个标签和关联，切换深色后由源码包打开，数据库版本变为 5，笔记和标签均为 0。与双端临时库重建测试一致。仅验证开发期重建，未验证旧版安装包无损升级。**已有本地数据的用户不能直接覆盖安装。**
- 云函数本地 31/31，Android 主机常规测试 133 项通过，另用独立临时账号验证真实网关登录恢复、并发上传与增量分页，3 项通过，无跳过。按 UID 清理 24 条测试记录，5 个集合及测试账号回查均为 0。历史双端联调见[阶段 04](../04-sync/tasks.md)。本候选版未完成真机跨端互换发送方及最低系统全场景回归。

### 05.3 Room 重新定版

保留六张表，数据库版本从 1 重新起算。Android、iOS 模拟器和真机目标生成的 [1.json](../../../../shared/shared/schemas/com.lazynotes.shared.notes.NotesDatabase/1.json) 与重置前 v5 只差版本号。以下记录使用当时的开发期重建配置。现已关闭破坏性重建，详见[六表 v1 验证记录](../03-local-storage/tasks.md#六表-v1-基线)。

2026-12-26，Android API 36 模拟器 175/175、iOS 27 模拟器 173/173 通过。覆盖独立临时库 v2、v5 重建及重开后的读写。已重新发布本地 Maven 产物，未覆盖真机安装。

### 05.4 原候选版交付状态

版本统一为 0.3.0，Android versionCode 和 iOS Build 均为 3。已更新接口基线、README 与变更记录。旧开发库无需迁移，仍需补齐最低系统及双端回归，再由负责人确认。未打标签，未发布。
