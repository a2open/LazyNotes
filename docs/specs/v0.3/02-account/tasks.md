# v0.3 · 02 身份与个人主页任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [ ] 02.1　用两个测试账号验证邮箱验证码注册、密码登录、会话刷新与恢复、失效、改密和注销二次验证
- [ ] 02.2　验证服务端按会话隔离数据、操作去重、删除优先与增量读取
- [ ] 02.3　建立共享会话状态和平台会话存储适配
- [ ] 02.4　双端实现个人主页及资料编辑
- [ ] 02.5　区分退出与注销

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
