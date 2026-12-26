# v0.3 · 05 共享库分发与双端验收任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [x] **发布前 P0**　核对 [04.6 同步失败隔离](../04-sync/tasks.md#046-同步失败隔离) 全部完成，归档 L01、A02 的校验对照结果及 Android、iOS 互换发送方的恢复记录。未通过不得发布 v0.3。
- [x] 05.A 预研　在隔离副本验证统一版本目录、Android 两种构建、两种 iOS Kotlin 目标和 Room schema。记录 [SKIE 与 CPF 的兼容性限制](../../../architecture/v0.3-toolchain.md)。
- [x] 05.A　在正式工程迁移版本目录，调整 SDK、插件、依赖与 Kotlin 解构语法，锁定两套 Wrapper，复验依赖图、主机测试、旧库读写与不兼容库保护。
- [x] 05.B　在 Mac 切换 SKIE 与 Xcode 脚本，迁移 Swift 类型、StateFlow 订阅及自检，复验 TS13、ST08、AT01。核对 Swift 6 Debug 和 Release。
- [x] 05.C 实现　最低系统改至 iOS 16.0，迁移模型、滚动与监听 API，更新开发规则和深浅色预览。
- [x] 05.C 运行验收（已处理）　iOS 16.0 的短列表、输入法、标签弹窗和搜索定位，以及 16.0–16.3 的搜索拖动行为。
- [x] 05.1　在新基线重验 Android 独立 Maven 消费与源码切换，更新 shared/API.md。
- [x] 05.2 iOS 独立构建（已处理）　新基线下的 SKIE framework、SwiftPM 导入、模拟器和真机链接、订阅取消、Room 打开及源码回切。
- [x] 05.3　[双端回归](#053-双端回归)（已验收）
- [ ] 05.4　核对三工程版本、API、变更日志、README 与独立配置说明

## 05.C 验证记录

2026-12-26，基于 `8daa199`，Xcode 27.0、Swift 6，macOS arm64。

- **部署目标**　应用与本地 SwiftPM 清单改为 16.0。Debug 模拟器、签名 Debug 真机和未签名 Release 的主程序均通过 `vtool -show-build` 核对最低版本 16.0。XCFramework 的两种 arm64 静态库成员最低版本为 14.0 或 15.0，共享层模拟器测试程序为 15.0。
- **运行检查**　iOS 18.1.1 真机通过源码构建、覆盖安装和启动。iOS 27 模拟器通过 TS13、ST08、AT01。TS13 新增独立草稿发布断言。
- **界面回归**　在独立 SwiftPM 工程副本用临时 XCUITest 在全新 iOS 27 模拟器运行。浅色与深色均验证发送单条笔记、顶部对齐、长按编辑并保存、打开并取消标签编辑、搜索后返回原行。深色额外验证收键盘后对齐、编辑自动聚焦、输入关键词及拖动单条结果收键盘。观察到搜索返回后高亮。浅色另追加 6 条多行笔记，搜索首条并返回时间线通过。
- **本次验证范围**　当时仅安装了 iOS 27 模拟器运行时，未覆盖 iOS 16.0 上的上述流程、长列表定位及 16.4 之前无 `scrollBounceBehavior` 时的短列表交互。

## 05.B 与 Coil 降级验证记录

2026-12-26，macOS arm64，基于 `c5f3a83` 的 05.A 与 05.B 工作区。JDK 25，Xcode 27.0。

- **iOS**　SKIE 0.10.17 生成静态框架。Swift 6 Debug 模拟器与 Release 通用 iOS 设备构建通过，后者关闭签名。iOS 27 模拟器运行 `-checkTimelineStore`，TS13、ST08、AT01 均通过，覆盖首帧、主线程更新、取消与恢复订阅、游客账号首帧为 `nil`。
- **Android**　将 Coil Compose 和 OkHttp 网络模块从 3.7.0 降至 3.6.3。源码和独立 Maven 两种模式均通过 Debug 构建及单元测试，运行时均解析到 Kotlin 标准库 2.4.21，未强制覆盖版本。应用单元测试 12/12，Android 16 模拟器界面测试 45/45，包含头像缓存、通用图片缓存及个人资料页。
- **共享层**　Android 主机测试通过 137 项，跳过 3 项真实云端用例。iOS 27 模拟器测试 183/183。
- **05.2 iOS 独立构建**　打包时启用 SKIE 分发模式生成 Swift 模块接口。在无共享源码的独立工程中通过 SwiftPM 引入 XCFramework，arm64 模拟器和未签名 iOS 设备目标均构建成功。独立包及切回源码后，模拟器均通过上述三项自检。源码模式在 iOS 18.1.1 真机目标复现旧 Swift Export 模块遮蔽 SKIE 框架，移走旧构建产物后，Debug 签名构建、覆盖安装与正常启动通过。该次验证未在实体 iPhone 上运行 SwiftPM 独立包。

## 05.A 与 05.1 验证记录

2026-12-26，macOS arm64，基于 `c5f3a83` 的 05.A 工作区。JDK 25，Xcode 27.0。两套 Wrapper 均为 Gradle 9.7.0，发行包固定相同的 SHA-256。AGP 9.3.1，Kotlin、序列化和 Compose 编译器插件 2.4.21，KSP 2.3.11。保留应用 compileSdk 37.1、共享层 37.0、targetSdk 37 与最低 API 26。

- **共享层**　在 `shared/` 通过 `:shared:testAndroidHostTest`、`:shared:connectedAndroidDeviceTest`、`:shared:compileKotlinIosArm64`、`:shared:compileKotlinIosSimulatorArm64` 和指定已启动模拟器的 `:shared:iosSimulatorArm64Test`。主机 137 项通过，3 项真实云端用例按默认配置跳过。Android 16 模拟器 185/185，iOS 27 模拟器 183/183。设备测试在同版隔离副本中运行。
- **旧库**　在 Android 模拟器用迁移前 Room 3.1.0-rc01 写入游客和账号笔记各一条、各自标签及账号队列两条。用 Room 3.0.2 打开原文件，核对隔离、正文、标签、待发操作 ID 和顺序。两个空间分别编辑，重开后新正文仍在，账号队列为三条。单表 v1、开发版 v2 和 v5 拒绝打开并保留数据。空目录重新生成 Android 和两个 Apple 目标的六表 v1，三份 JSON 与迁移前逐字节一致，身份哈希为 `35cd7899b3ac78b099616a9e10710819`。
- **Android 分发**　用[本地发布命令](../../../../shared/README.md#本地分发)写入临时仓库，核对快照与源目录文件一致。无共享源码的副本指定仓库和快照路径，原工程显式使用源码。分别用 Android Wrapper 离线通过 `:app:assembleDebug`、重复类检查和 `:app:testDebugUnitTest`（各 12/12）。`debugRuntimeClasspath` 分别只有 `shared-android:0.3.0` 或 `project :shared:shared`。
- **Coil 降级前的依赖解析**　两个消费模式均解析到 Room 3.0.2、SQLite bundled 2.7.0、Ktor 3.5.1、序列化与协程 1.11.0。共享层独立运行时 Kotlin 标准库为 2.4.21。应用的 `:app:dependencyInsight --configuration debugRuntimeClasspath --dependency org.jetbrains.kotlin:kotlin-stdlib` 显示 Coil 3.7.0 请求 2.5.0，两个模式均选中 2.5.0。保留原生 UI 依赖，未强制降低运行库版本。
- **Swift Export 过渡验证**　新 DerivedData 的 Debug 模拟器构建通过。`-checkTimelineStore` 输出 TS13、ST08、AT01 三条成功记录。导出期间 Kotlin 工具后台线程报 `IntellijCoroutines` 类缺失，任务仍成功。05.B 切换 SKIE 后仍须重跑完整验收。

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

### 05.3 双端回归

**验收结论**　2026-12-26，负责人确认 05.3 已验收。

2026-12-26，macOS，基于 `f243df3`，两端均以共享源码构建。iOS 临时测试工程编译时间线时 Swift 无法诊断布局表达式。为可选滚动回调显式声明类型后，原工程 Debug 和临时工程均构建成功。菜单关闭时仍不观察偏移。

| 环境 | 本轮结果 |
|---|---|
| Android 16 / API 36，medium_phone，arm64 | Debug 构建通过。浅色 uiTest 45/45，应用单元测试 12/12。系统就绪后使用 AndroidJUnitRunner 执行共享层设备测试 185/185。 |
| iOS 27，iPhone 17 模拟器，arm64 | 共享层 183/183。默认独立模式下钥匙串测试返回 `-25291`，按 [shared 说明](../../../../shared/README.md) 传入已启动设备的 `-PiosTestDevice=<UDID>` 后全量通过。 |
| 本地服务与主机 | 云函数 35/35，Android 共享层主机测试 137 项通过。未配置真实账号，跳过 3 项 CloudBase 联调。 |

- **游客界面**　Android 深色飞行模式、iOS 浅色和深色均验证首次空态、连发两条、进程重启、长按编辑保存、搜索并返回对应行、直接删除两条、重启恢复空态。iOS 另验证打开并取消标签编辑。同版本 Debug 覆盖安装后，iOS 六表 v1 中两条笔记的 ID、正文和创建、修改时间均未改变。Android 再写入一条，切回浅色后用同一 Debug APK 覆盖安装，原文可读，删除后回到空态。
- **长列表复现与回归**　iOS 27 深色，发送一条 33 行笔记和一条短笔记，重启后列表整体模糊，底部短笔记长按不显示菜单。仅在 iOS 26 及以上关闭倒置时间线的垂直滚动边缘效果后，截图确认正文清晰。临时 XCUITest 验证长按短笔记出现「编辑」，向下拖动列表后菜单消失。
- **数据库路径**　双端临时库覆盖全新建库、六表 v1 写入后重开、编辑和删除持久化。单表 v1、开发版 v2、v5 均拒绝打开并保留原数据。未验证旧安装包覆盖升级。
- **用例范围**　T01–T06 的时间分组、草稿、重试和编辑删除，S01–S02 的标签交集、日期过滤及标签管理，L01 的正文与标签限制均有自动化覆盖。A01–A05 的合并数量、失败隔离、冲突、删除和切号通过共享层契约验证。真实网关互换发送方见 [04.6](../04-sync/tasks.md#046-同步失败隔离)，本轮未重跑。
- **本轮覆盖限制**　本机仅安装 API 36 和 iOS 27 运行时，获取 API 26 镜像时无法解析 `dl.google.com`。本轮未覆盖 API 26、iOS 16.0、双端真机和真实账号互换发送方。

### 05.3 重置前的设备与升级验证

- Android API 36 独立模拟器首次启动测试进程中断，重跑 UI 45/45，含认证、导航、个人主页、标签、检索、时间线与缓存。共享层 Android 设备测试 174/174。小米 Android 14 拒绝安装测试 APK。SDK 仅有 API 36，Google 仓库域名解析失败，API 26 尚未覆盖。
- iOS 模拟器共享测试 172/172。临时模拟器先以浅色默认设置打开新库，再用 v2 导出 schema 建立 1 条笔记、1 个标签和关联，切换深色后由源码包打开，数据库版本变为 5，笔记和标签均为 0。与双端临时库重建测试一致。仅验证开发期重建，未验证旧版安装包无损升级。**已有本地数据的用户不能直接覆盖安装。**
- 云函数本地 31/31，Android 主机常规测试 133 项通过，另用独立临时账号验证真实网关登录恢复、并发上传与增量分页，3 项通过，无跳过。按 UID 清理 24 条测试记录，5 个集合及测试账号回查均为 0。历史双端联调见[阶段 04](../04-sync/tasks.md)。本候选版未完成真机跨端互换发送方及最低系统全场景回归。

### 05.3 Room 重新定版

保留六张表，数据库版本从 1 重新起算。Android、iOS 模拟器和真机目标生成的 [1.json](../../../../shared/shared/schemas/com.lazynotes.shared.notes.NotesDatabase/1.json) 与重置前 v5 只差版本号。以下记录使用当时的开发期重建配置。现已关闭破坏性重建，详见[六表 v1 验证记录](../03-local-storage/tasks.md#六表-v1-基线)。

2026-12-26，Android API 36 模拟器 175/175、iOS 27 模拟器 173/173 通过。覆盖独立临时库 v2、v5 重建及重开后的读写。已重新发布本地 Maven 产物，未覆盖真机安装。

### 05.4 原候选版交付状态

版本统一为 0.3.0，Android versionCode 和 iOS Build 均为 3。已更新接口基线、README 与变更记录。旧开发库无需迁移，仍需补齐最低系统及双端回归，再由负责人确认。未打标签，未发布。
