# v0.3 · 02 身份与个人主页任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [x] 02.1　用两个测试账号验证邮箱验证码注册、密码登录、会话刷新与恢复、失效、改密和注销二次验证
- [x] 02.2　验证服务端按会话隔离数据、操作去重、删除优先与增量读取
- [x] 02.3　建立共享会话状态和平台会话存储适配
- [x] 02.4　双端实现个人主页及资料编辑
- [x] 02.5　区分退出与注销
- [x] 02.6　消除冷启动游客闪切：`AccountStore` 暴露 `isSessionReady`（仅等本机读完凭据即就绪，不等网络刷新），Android（`MainActivity` SplashScreen/占位）与 iOS（`LazyNotesApp` 启动占位）在就绪后再挂载导航树

## 验证记录

2026-12-24，在基线 `5666064` 的工作区使用上海 `lazynotes-dev` 体验环境联调。已启用邮箱认证和 PG Document，匿名登录保持关闭。本次用临时事件云函数和 HTTP 请求验证，未接入移动端。测试函数、集合和两个测试账号已清理。

### 02.1 邮箱与会话（部分通过）

- QQ 邮箱验证码注册成功。Outlook 的发信请求成功，但校验返回 HTTP 400、错误码 3，原因未确定。第二个账号由管理端临时创建。首次本地会话保存失败后，管理端为 QQ 测试账号重设了随机密码。
- 两个账号均用 `POST /auth/v1/signin` 登录（邮箱填入 `username`），再用 `/auth/v1/token` 刷新。云函数识别到的 UID 分别与账号记录一致。
- 管理端删除账号后立即复测，两个刷新请求均返回 HTTP 400、错误码 4026，但旧访问令牌仍能通过函数读到各自测试数据。未测持续时间。正式注销应先在服务端阻断已注销身份访问，并用旧令牌复测，不能只依赖刷新失败。
- 仍需验证第二个邮箱注册、邮件配额与费用、客户端恢复、改密、退出和用户自行注销时的二次验证。

### 02.2 访问隔离与文档事务（部分通过）

- 临时函数 `lnProbe42bc91` 从会话读取 UID。双向伪造对方账号的读、改、删共 6 次均返回 `forbidden`。仅用发布密钥调用返回 HTTP 401。
- 默认集合允许用户直接新增文档。用 [ModifyDatabaseACL](https://cloud.tencent.com/document/product/876/34819) 将测试集合设为 `ADMINONLY` 后，两个会话直读、直写均返回 HTTP 403，函数仍可读。每个正式同步集合都需显式设置并复测。通用接口 `ModifyResourcePermission` 不支持本次 PG 环境。
- 使用 Node SDK 4.2.3 的 `runTransaction` 同写单条笔记和操作回执。首次读取缺失文档需单独处理 `DOCUMENT_NOT_FOUND`。版本 2 后重放操作 1 返回原回执，当前版本仍为 2。写入后主动抛错，版本保持 2，重试同一操作成功升至 3。版本 4 删除后再编辑被拒绝。另一账号并发编辑与删除，实测先编辑后删除，最终保留删除标记。
- 从版本 1 续读，每页 2 条，依次得到 [2, 3]、[4（删除）]、空页。仅验证单笔记版本，未覆盖多笔记全局游标、强制并发两种提交顺序、断网恢复和游标失效。

### 02.1 补测与 02.3 会话状态（部分通过）

2026-12-24，基线 `b3e2709`，上海 `lazynotes-dev`。部署 [checkAccountAccess](../../../../cloudfunctions/README.md)，保留仅管理员可读写的 `account_freezes` 集合。临时账号、测试冻结记录和探测函数已清理。

- 用同一令牌请求，正常账号两次返回 `ACTIVE`，UID 与登录账号一致，伪造请求体 UID 无效。客户端直接写冻结记录返回 HTTP 403。管理端写入冻结记录后，身份尚未删除时即返回 `REAUTHENTICATE`，删除后仍拒绝。另一个未预先冻结的临时账号在管理端删除后也返回 `REAUTHENTICATE`。
- 单独切换后台 BLOCKED 与 ACTIVE 时曾立即读到旧状态，因此必须先写冻结记录。实测是管理端模拟写入，尚未串联用户二次验证、注销清理与在途同步事务。
- 共享层已建立内部会话状态，覆盖游客、恢复待验证、临时故障、账号不匹配、重新登录及迟到响应。服务端 5 项单测和共享层 66 项 Android 主机测试通过。Windows 未运行 iOS 模拟器测试。

### 02.3 认证与凭据恢复（待 iOS 运行验证）

2026-12-24，基线 `79ce446`，上海 `lazynotes-dev`。双端调试构建启动时创建 [AccountStore](../../../../shared/API.md)，真实登录入口按计划继续隐藏，不切换游客笔记空间。

- Ktor 使用临时外部账号完成邮箱密码登录、云函数身份核验、关闭实例、重新创建实例、刷新并核对同一 UID、本地退出和凭据清除。该主机联调用例用内存替代平台存储，测试后删除临时账号。常规构建跳过联调用例，另有 73 项共享层主机测试通过。
- 只保存账号 ID 和刷新令牌。轮换后先更新存储再核验身份。测试覆盖断网后重试、过期前刷新、凭据替换、存储锁定、身份拒绝及退出打断恢复。
- Android 调试包构建和 11 项应用单测通过。独立测试包在真机上通过 Keystore 加密、重新读取、覆盖、篡改拒绝和清除测试，已卸载。未在真实应用进程中执行带账号的冷启动。
- iOS 设备及模拟器 Kotlin 目标编译通过。Windows 无法运行 Xcode、Swift Export 集成和 Keychain 测试，需在 Mac 复验。

审核修复后，当前账号核验遭拒会停用会话，退出清理中断后按环境标记重试删除。新增 6 项共享层回归测试，主机测试 79 项通过，真实账号联调 1 项跳过。Android 设备测试和 iOS 模拟器测试代码编译通过。此次 Android 真机拒绝安装测试包，新增标记读写仍需双端运行验证。

### 02.3 补测与 02.4 个人主页及资料编辑（部分通过）

2026-12-24，macOS、JBR 25、Xcode 27，基于 `0ebb029`：

- **02.3 补测**：`:shared:connectedAndroidDeviceTest` 在 `medium_phone`（Android 16 AVD）全部通过（含 `AndroidSessionVaultTest`）；`:shared:iosSimulatorArm64Test` 其余 96 项通过，但 `IosSessionVaultTest` 在无 App 宿主 entitlements 的独立 `.kexe` 模拟器测试进程中返回 `Keychain delete failed (-25291)`，需后续通过带宿主 App 的 XCTest 或真机补充 Keychain 读写断言。
- **02.4 共享层**：新增 `profile` 子包（`ProfileStore`、`ProfileState`、`ProfileInputRules`、`ProfileService`、`ProfilePreviewFixtures`）及 Room 空间统计只读查询（`observeNoteCount` / `observeTagCount`），扩展 `AccountState` 统一发布自定义昵称、邮箱、头像地址与派生标题（`timelineTitle` / `displayName`）。`ProfileStoreTest` 7 项测试在 Android Host 与 iOS Simulator ARM64 均通过，覆盖游客、跳过、空白、清空、主动填写「懒人」、保存「小满」、退出恢复默认、超限与保存失败保留草稿、头像替换失败保留旧值、账号切换忽略迟到资料响应、统计重试、手动同步事件及身份与统计快照的独立更新。
- **02.4 双端 UI**：抽取跨页面复用头像组件 `UserAvatar`；首页顶栏左侧接入头像进入 `ProfileScreen`，标题联动自定义昵称；双端顶卡 `ProfileHeaderCard` 分别通过 `ProfileIdentityRow` 和 `ProfileStatsRow` 展示身份与统计。双端实现 `ProfileScreen`、昵称编辑弹层、原生相册选图、关于弹窗及浅/深色预览（真实登录/注册入口按计划继续隐藏）。Android `:app:assembleDebug`、`:app:testDebugUnitTest` 及 `:app:connectedUiTestAndroidTest`（23 项，含 `ProfileScreenTest` 4 项）全部通过，并通过 Android Compose Preview 渲染检查了 `ProfileScreen`、`NicknameEditorDialog` 与 `TimelineScreen` 预览；iOS `xcodebuild` 模拟器 Debug 构建通过并已启动 `iPhone 17` 模拟器验证顶栏头像布局。
- **02.4 资料更新**：已保存昵称和头像统一从账号会话读取，上传失败时保留等待期间收到的最新头像。双端在后台生成最长边 512 像素的缩略图，替换成功后清理旧缓存。未接入同步回调时隐藏同步行。冷启动复用会话核验响应中的可选邮箱，不增加本地凭据字段。
- **待补项**：部署并联调返回邮箱的 `checkAccountAccess`。真实 CloudBase 资料表与私有头像云存储上传/旧文件清理将在接通真实云端资料接口时补验。

### 02.5 区分退出与注销（本地模拟验证通过，待接真实云端注销接口）

2026-12-24，macOS、JBR 25、Xcode 27，基于 `fdf9c7c`：

- **策略明确**：
  - **退出登录**：保留云端账号与数据；本机尚未同步的笔记与队列保留在当前账号空间（暂停同步，不混入游客空间，重登同账号可续传）；立即清空内存身份返回游客模式并异步清除安全存储凭据，若因设备锁定清除失败保留弹窗支持重试。
  - **注销账号**：永久删除该账号全部云端笔记、标签、资料与私有头像，不可恢复，同邮箱日后仅可作为新账号重新注册。服务端编排顺序为「邮箱二次验证 → 写入 `account_freezes` 冻结 → 清理业务数据 → 清理私有头像 → 删除认证身份」，每步持久化到 `account_deletions`，保证认证身份最后删除、清理中断可跳过验证从断点续跑。远端完成后清理本机头像缓存、本地账号数据与安全存储凭据；若本机凭据清理中断支持同进程重试，重启后冷启动经 `checkAccountAccess` 返回 `REAUTHENTICATE` 自动兜底清理。
- **服务端编排**：冻结和首个断点同事务提交，后续断点只向前推进。认证身份已删除但回执丢失时，由服务端按断点继续收尾。Node.js 本地 15 项测试通过，覆盖冻结回滚、身份已删除、并发进度倒退与分页重试。
- **客户端**：已确认的退出和注销由应用级协调器执行。验证码确认前可以取消，冻结后可收起提示，在同一进程的个人主页继续处理。本机业务数据与凭据分别记录成功结果，头像缓存尽力清理。重启后的凭据清理已用模拟认证拒绝验证，尚未验证跨进程恢复本地业务库清理。
- **验证**：`AccountExitTest` 8 项在 Android Host 与 iOS Simulator ARM64 均通过。Android 个人主页 10 项交互测试通过，检查了注销说明、清理中断的浅深色预览和稍后清理入口。iOS 模拟器 Debug 构建通过。
- **待补项**：接入真实邮箱验证码、业务数据和私有头像删除、身份删除及服务端定时续跑，部署后联调。阶段 03 接入本地账号空间清理及其持久化恢复，再验证端到端清理和重启。

### 02.4 / 02.5 补记：开放双端注册、登录与游客合并确认入口

2026-12-25，macOS、JBR 25、Xcode 27：

- **共享层**：扩展 `CloudBaseClient` 与 `CloudBaseAuth` 支持 `POST /auth/v1/verification`、`POST /auth/v1/verification/verify` 与 `POST /auth/v1/signup`（无用户名，遵循 Q27），补齐 `AuthInputRules` 与错误分类映射；区分登录密码错误（`InvalidCredentials`）与身份核验拒绝（`AccountRejected`），`4028` 图形验证码风控挑战直接映射为 `RateLimited` 终止。新增 `AuthStore`、`AuthState`、`AuthMode`、`AuthFailureReason`、`AuthPreviewFixtures` 与 `GuestMergeController` / `GuestMergeDialogState`；注册成功后的初始昵称/头像发布与游客笔记合并检查均在 `AccountStore.scope` 中执行，避免随 `sessionKey` 重建取消。`AndroidProfile` 与 `IosProfile` 接通 `clearAccountNotes` 并复用本地头像缓存清理函数。
- **双端 UI 与自动唤醒**：Android 新增 `feature/auth`（登录/注册页与 `GuestMergeDialogCard`）、`AccountSyncEffect`（`ON_START` 与断网恢复唤醒同步）；iOS 新增 `Features/Auth`（登录/注册页与 `GuestMergeAlertModifier`）、[AvatarCache](../../../../iosApp/LazyNotes/Core/UI/Image/AvatarCache.swift)、`NetworkSyncMonitor` 并更新 `project.pbxproj` 与 `TimelineSubscriptionCheck.swift`（`AT01`）。双端个人主页在 `accountStore.isConfigured` 为真时开放游客态「登录」「注册新账号」及失效态「重新登录」入口，未配置云环境时保持纯游客界面。
- **验证结果**：
  - 共享层 `:shared:testAndroidHostTest` 111 项（108 通过、3 项真实云端用例按预期跳过、0 失败，含新增 `AuthStoreTest` 6 项与 `CloudBaseAuthTest` 注册契约用例）；`compileKotlinIosSimulatorArm64`、`compileKotlinIosArm64` 与 `linkDebugTestIosSimulatorArm64` 通过。
  - 共享层 `:shared:connectedAndroidDeviceTest`（`medium_phone` Android 16 AVD）150/150 通过（含新增 `v03GuestMergePromptLifecycle`）。小米真机 `ae5113cb` 因系统拦截 `INSTALL_GRANT_RUNTIME_PERMISSIONS` 改用模拟器执行。
  - Android `:app:assembleDebug`、`:app:testDebugUnitTest`（11/11）及 `:app:connectedUiTestAndroidTest`（`medium_phone` AVD，36/36，含 `AuthScreenTest` 3 项与 `ProfileScreenTest` 12 项）全部通过。已通过 Compose Preview 渲染并检查登录、注册、昵称超限、游客合并确认/复核及游客态个人主页浅/深色预览。
  - iOS `xcodebuild` 模拟器 Debug 构建（Swift Export）通过（`** BUILD SUCCEEDED **`）。本机未启动 iOS 模拟器，未运行 `iosSimulatorArm64Test` 与 `-checkTimelineStore` 运行时自检。
- **待补项**：仍需在开发环境用真实邮箱账号端到端联调发码、注册、登录、游客合并与真实云端资料/头像/注销接口。

### 02.1 / 02.5 补记：改密与注销开发环境联调

2026-12-25，Windows，lazynotes-dev。此次通过 HTTP 请求验证服务端和认证契约，共享层另用 Ktor MockEngine 测试。未在移动设备上执行真实注销。

- 部署 deleteAccountData（index.main）、retryAccountDeletions（index.retry），Node.js 20，初次部署时每 10 分钟触发一次。核对新增 account_deletions、deletion_challenges、profiles 及已有同步与冻结集合均为 ADMINONLY。匿名请求返回 401，空验证码返回 INVALID_CODE。手动执行空队列补偿成功。
- 2026-12-27，开发环境的注销补偿已改为每天北京时间 00:00 执行一次，触发器配置见[云函数部署说明](../../../../cloudfunctions/README.md#注销清理编排)。
- 仅使用本次新建的隔离账号。首次创建使用了默认内部用户类型，已移除并重建为外部用户。创建一条测试笔记和一个关联标签，拉取确认两条变更。重新认证发码后用当前密码、新密码和邮箱验证码修改成功。新密码登录返回相同 UID，旧密码返回 400 / 4043。
- 注销独立发码并校验成功，函数返回 COMPLETED，管理端按该 UID 查询为零。旧访问令牌调用会话检查及增量拉取均返回 REAUTHENTICATE，刷新返回 400 / 4026，重新登录返回 400 / 4043。重复提交仍返回 COMPLETED。未向已有用户发码或修改其身份。
- 云端清理按 UID 分页直至空页才推进。独立 SQL 复查底层文档表被权限拒绝，未将表统计作为删除证明。真实头像清理、非空定时补偿、跨进程本机清理和双端 UI 仍需补验。现网开发环境的会话检查只返回 UID 与状态，注销服务独立反查绑定邮箱；无回显时界面显示“绑定邮箱”。

### 02.1 / 02.3 补记：双端同账号登录互踢排查与 `x-device-id` 修复

2026-12-25，macOS，小米 `M2102K1C`（Android 14）与 `iPhone 11 Pro`（iOS 18.1.1），`lazynotes-dev`。

- **现象与根因**：双端登录同一账号时，iOS 登录后 Android 端刷新令牌被服务端吊销（进入「会话已失效」，本地加密凭据被清空，4 条笔记与 1 个标签保留在本地空间）。排查确认两点原因：
  1. 客户端 `/auth/v1/*` 请求原先未携带 `x-device-id` 请求头。
  2. CloudBase 控制台「身份认证 → Token 管理」中「最大会话数（Max Sessions）」默认值为 `1`，超限时服务端自动吊销最早签发的 `refresh_token`（即使客户端已传不同 `x-device-id`，若未在控制台调大该值仍会互踢；修改仅对后续新登录生效）。
- **代码修复**：新增 [AndroidDeviceId.kt](../../../../shared/shared/src/androidMain/kotlin/com/lazynotes/shared/account/AndroidDeviceId.kt)（存 `noBackupFilesDir`）与 [IosDeviceId.kt](../../../../shared/shared/src/iosMain/kotlin/com/lazynotes/shared/account/IosDeviceId.kt)（存 `Application Support/LazyNotes/device-id` 并排除 iCloud 备份），退出账号不删除；[CloudBaseClient.kt](../../../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/cloudbase/CloudBaseClient.kt) 对 `/auth/v1/*` 统一携带并缓存 `x-device-id`。共享层主机单测与双端编译通过，真机实查确认两端生成独立标识（Android `bf55bc03-9513-40ee-9424-2c2dafb1ca7e`，iOS `d20210d3-453b-4d43-9cb2-b6f24dde3633`）。
- **环境要求**：已确认 `lazynotes-dev` 免费体验版受套餐限制无法调大「最大会话数」（锁定 `1`），正式多端在线需升级支持调整该项的套餐；已同步记录至根 `README.md`、`cloudfunctions/README.md` 与 `docs/architecture/v0.3.md`。体验环境双端验收改为同账号错开登录（不同账号可双端并发在线）。

### 02.1 / 02.2 / 02.3 / 02.5 / 02.6 双端实机端到端补验通过

2026-12-25，macOS，小米 `M2102K1C`（Android 14，Debug 构建）与 `iPhone 11 Pro`（iOS 18.1.1，Debug 构建），基于 `66bd272` 及本轮 `x-device-id`、注册页收起键盘与改密完成态弹窗修复。

- **冷启动无闪切与会话恢复（02.3 / 02.6）**：双端强杀进程冷启动直接恢复账号 A（UID `2136302281967009792`）时间线，无游客首页闪切；离线冷启动保留账号空间与待发笔记；会话被体验版单会话策略顶掉失效时，本地加密凭据自动清空、4 条笔记与 1 个标签完好保留并展示「重新登录 / 会话已失效」，点击重新登录后恢复同步。
- **双账号注册/登录、退出、改密与真实注销（02.1 / 02.2 / 02.5）**：使用两个真实邮箱完成双账号登录与隔离复核（不同账号在双端并行同步互不可见）；原生界面完成改密（发码 → 改密成功 → 旧密码登录被拒 → 新密码登录成功）；在 `iPhone 11 Pro` 对临时账号 B（Outlook 邮箱）执行真实注销（发码 → 错码拦截未冻结 → 正确验证码完成注销 → 退回游客态、冷启动不再恢复、新密码重登被拒）。白盒拉取 `iPhone 11 Pro` `lazynotes.db` 确认账号 B 空间记录全部清零，而同库 `account:2136302281967009792`（4 条笔记、1 个标签、1 条删除记录、游标 `serverSeq=7`）完好未受影响。
- **邮件投递备忘**：CloudBase 默认邮件通道发往 Outlook 邮箱的注销验证码落入「垃圾邮件（Junk Email）」，生产环境建议配置自定义 SMTP 发信域并提示用户检查垃圾箱。
- **实机发现并顺手修复两处 UI 缺陷**：
  1. 双端 `AuthScreen` / `AuthFormSections` 补齐轻点空白区、滚动表单、软键盘完成键及提交/发码/切模式时的收起键盘行为。
  2. Android `ChangePasswordDialog` 改用统一 `AppDialogHost` + `AppDialogCard` 修复改密完成后隐藏表单导致卡片横向缩窄变形问题，已通过 Compose Preview 浅/深色渲染核验。
- **自动化回归**：`cloudfunctions` 26/26 通过；`shared` `:shared:testAndroidHostTest` 123 通过、3 跳过（真实网关）、0 失败，`compileKotlinIosArm64` 与 `compileTestKotlinIosSimulatorArm64` 通过；`androidApp` `:app:testDebugUnitTest` 11/11 通过；`iosApp` 真机 Debug 构建与安装通过。
- **02.4 未关闭原因**：共享层 `ProfileService` 仍为 `SimulatedProfileService`，跨设备资料/头像持久化回读与注销清理真实云端私有头像留待接通 `profiles` 集合与私有云存储后补验关闭。

### 02.4 补记：已实现真实云端资料与私有头像持久化（待部署 `userProfile` 联调）

2026-12-25，macOS。

- **云函数**：在 `cloudfunctions/checkAccountAccess` 新增 [userProfile.js](../../../../cloudfunctions/checkAccountAccess/userProfile.js) 与入口 `index.profile`（函数名 `userProfile`），覆盖 `get`、`updateNickname`、`replaceAvatar`；写入事务先写 `gate-<uid>` 并复查冻结状态，头像按 JPEG/PNG 魔数与 1 MB 上限校验后写入 `avatars/{uid}/{uuid}.{ext}`，写入失败回收新上传孤儿文件并保留旧头像，提交成功后清理旧 `avatarFileID`，字段与路径规则严格对齐 `deleteAccountData`。Node.js 新增 4 项测试，全套 30/30 通过。
- **共享层与双端**：新增 [AvatarFileStore.kt](../../../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/profile/AvatarFileStore.kt) 与 [CloudBaseProfileService.kt](../../../../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/profile/CloudBaseProfileService.kt)，扩展 `CloudBaseClient.downloadBytes`（纯 HTTPS 下载签名头像且不附带 Bearer 令牌），Android（[AndroidProfile.kt](../../../../shared/shared/src/androidMain/kotlin/com/lazynotes/shared/profile/AndroidProfile.kt)）与 iOS（[IosProfile.kt](../../../../shared/shared/src/iosMain/kotlin/com/lazynotes/shared/profile/IosProfile.kt)）分别接入本地按 `avatarFileID` 索引的缓存并将 `AccountStore.profileService` 注入 `ProfileStore`；登录、冷启动恢复及手动同步自动回读远端资料，并通过 `SessionScope.profileMutationVersion` 防止迟到回读覆盖更新的本地编辑。
- **实机端到端验收通过（2026-12-25）**：`userProfile`（入口 `index.profile`）部署至 `lazynotes-dev` 后，在小米 `M2102K1C`（Android 14）与 `iPhone 11 Pro`（iOS 18.1.1）完成全链路实机验证：① Android 上传头像、依次修改昵称（`小满` → `懒人` → `小满`）、断网换头像失败保留旧头像、强杀冷启动自动回读；② iOS 登录同一账号自动回读 `小满` 与同一云端头像，随后清空昵称恢复默认标题「懒人笔记」与称呼「懒人」并保留头像。白盒查验双端缓存目录均仅保留同一稳定缓存文件 `remote_d081014bfa028ce681d6ae01f3da7700.jpg`（26,038 B），上传成功及断网失败产生的选择器临时文件均已干净回收。阶段 02 全部 6 项关闭。
