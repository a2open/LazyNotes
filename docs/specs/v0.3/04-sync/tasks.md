# v0.3 · 04 游客合并与跨端同步任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [x] 04.1　确认时单事务迁入全部游客笔记、登记待发操作并清空游客源，重启后由目标账号队列续传
- [x] 04.2　实现 syncPush 事件入口和共享层按账号串行上传，覆盖断网、重连、进程重启、超时丢回执及连续点击（本地验证）
- [x] 04.2 云端联调　在开发环境以两个独立临时账号验证并发上传、冻结与上传交错、回执重放和账号隔离
- [x] 04.2 双端补验　Android 和 iOS 实机切换会话，验证原生后台调度与网络恢复
- [x] 04.3　接入 syncPull，实现增量分页和事务应用，完成开发环境联调
- [x] 04.4　交换两端设备时间与上传顺序验证 A03
- [x] 04.5　接入气泡与个人主页，区分本地保存失败和云端失败
- [x] 04.5 双端补验　开放登录入口后，从原生界面断网写入、重试、切号，确认无旧账号草稿和同步标记

## 04.6 同步失败隔离

**v0.3 发布前必过 · P0 · 已通过**　[规格与验收](spec.md#同步失败隔离) · [实施计划](plan.md#046-同步失败隔离) · [发布清单](../05-release/tasks.md)

- [x] 04.6a　统一 KMP 和云函数输入规则。Android 与本地 Node.js 验证异常标签不入队、原文保留、游客合并失败不丢数据。
- [x] 04.6a 补验　在 Mac 运行 iOS 同组测试和原生预览。
- [x] 04.6a 云端补验　用部署后的 `syncPush` 复核边界样例。
- [x] 04.6b　区分内容拒绝、操作 ID 冲突、临时失败和认证失败，验证不误确认、不重复提交。
- [x] 04.6c　在真实 Room 临时库验证拒绝隔离、无关上传与拉取、重启、新增唤醒、修正恢复、删除优先和切号隔离。
- [x] 04.6d　用 Android 和 iOS 互换发送方，验证气泡与个人主页提示、另一端可见内容和标签关联。记录候选版本、运行环境及脱敏结果。

## 验证记录

### 04.6a、04.6d 真实网关与跨端恢复

2026-12-26，基于 `d62c799` 加本次工作区改动。上海开发环境更新 `syncPush` 后核对 `Active`、`index.push`。使用独立临时外部账号，测试结束后删除该 UID 的 67 条记录和账号，五个集合及身份回查均为 0。

- **L01、A02**　沿用下表的输入对照和游客合并回滚契约。真实网关接受 999 个汉字加 a 与 U+1ACF 及 9 个有效标签。追加一字、重复标签 ID、10 个标签、空白混合 U+FEFF、标签内部 U+FEFF 均返回 `CONTENT_REJECTED`。同一操作 ID 改正文返回 `OP_ID_CONFLICT`，原请求重放仍返回原回执，拒绝未占用序号。真实并发上传、分页及删除通过。
- **Android 16 模拟器 → iOS 27 模拟器 → Android 16 模拟器**　隔离副本使用临时 Room 库和真实登录、上传及拉取。双方分别写入带标签的 A 和独立的 B，仅在首次上传时把标签名替换成含空格的非法值以触发真实拒绝。两次都观察到 A 的失败标记，云端有 B 无 A。修正后队列清空、标记消失。另一端各收到一份 A、B，A 关联修正后的标签。
- **界面与调度**　Android Compose 与 iOS SwiftUI 原生预览分别核对红色感叹号、浅色「请检查标签或正文」和深色「同步异常，操作冲突」。跨端测试直接驱动共享仓储，后台唤醒与重试由双端模拟网关契约覆盖，未在真机手动走完整界面流程。并行安装曾中断 Android 测试，串行重跑后 185/185 通过。iOS 183/183，Android 主机常规 137 项通过，3 项联调默认跳过，本次另运行真实推拉两项。

### 04.6a–c 双端本地验证

2026-12-26，Mac，基于 `d62c799` 的工作区。Xcode 27.0，iPhone 18 Pro 模拟器（iOS 27.0）指定已启动设备后 183/183 通过。Android 16 模拟器 185/185 通过，Android 主机 137 项通过、3 项真实云端测试跳过。Node.js 25.9.0 本地云函数 34/34 通过。

- iOS Debug 构建通过。独立临时应用加载原生输入栏预览，浅色 1,001 字、深色 10 个标签、标签夹 U+FEFF、正文仅含空白和 U+FEFF 均保留输入、提示错误并禁用发送。
- 模拟网关区分归属不符、未知拒绝、内容拒绝、操作 ID 冲突和认证失败。双端真实 Room 临时库验证拒绝后独立上传、重开库、新增唤醒、修正恢复、失败标记清除、拉取游标保护、删除和账号隔离。
- 本轮只核对线上入口。后续部署及跨端结果见上方记录。

### 04.6a 输入校验与事务回滚

2026-12-26，Windows，基于 `330a50c` 的工作区。修复前，新增样例在共享层有 4 项失败，云函数有 2 项失败。修复后共享层 Android 主机测试 137 项通过，跳过 3 项真实云端测试。Android 11（API 30）临时模拟器 183/183，Node.js 20.19.5 本地云函数测试 33/33。未部署云函数，iOS 已注册同组契约，待在 Mac 验证。

| 样例 | [KMP](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/tags/NoteInputTest.kt) | [syncPush](../../../../cloudfunctions/test/syncPush.test.js) |
| --- | --- | --- |
| 标签首、中、尾含 U+FEFF | 整条草稿保留，无新增气泡。编辑正文中的井号仍是字面量 | 拒绝非法标签，不写对象、回执或序号。字面正文原样保存 |
| 空白、空白混合 U+FEFF、U+001C–U+001F、U+0085 | 无有效正文时不提交，手动标签内部禁止空白 | 拒绝同组正文和标签 |
| 999 个汉字加组合音标、家庭 Emoji 或 a 与 U+1ACF | 1,000 字通过，再加一字拒绝 | 同左。原运行时将最后一种样例计为 1,001 字，现按 Unicode 17 切分 |
| 9／10 个标签 | 忽略大小写去重后 9 个通过，10 个整笔回滚 | 9 个不同 ID 通过，重复 ID 或 10 个 ID 拒绝 |

[真实 Room 临时库](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/TagContract.kt)验证新增、编辑、改名和替换标签失败后，原文、标签、修订号和原有 10 条操作均不变。[游客合并](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/GuestMergeContract.kt)在预览后给第二条记录分别注入异常标签和无效正文。两次失败都保留两条游客记录，账号空间及队列为空。修正后迁入两条笔记和两个标签，队列共 4 条。拉取遇到异常内容时整页回滚，游标不前进。

Android 应用先在无共享源码的副本中使用本地 Maven 包，再在原工程切回源码。两种模式均通过 Debug 构建及重复类检查，单元测试各 12/12 通过。已检查输入栏、标签编辑和游客合并的浅色及深色 Compose 预览。Room 六表 v1 未变化。04.6b–d 仍待实施。

### 六表 v1 游客合并与资料刷新

2026-12-26，Windows，Android 11（API 30）模拟器。共享层设备测试 178/178 通过，主机测试 134 项通过，跳过 3 项真实云端测试。iOS 已注册同组契约，待在 Mac 验证。

- [游客合并契约](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/GuestMergeContract.kt)核对预览后新增、等量替换及编辑的实际正文和标签。重复确认后账号仍为 70 条，21 条操作不变。确认 8 条后重启，原账号保留同一组 13 条待发操作。第二条入队失败时两条游客笔记均保留。
- [资料请求契约](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/SyncProfileContract.kt)使用临时 Room、模拟上传 503 与假资料服务。在活跃会话中排除登录回读，对比改动前后的额外读取次数。普通新增 0 → 0，间隔重试 10 次为 10 → 0，连续点击 10 次为 1 → 0，合并一次为 1 → 0。间隔重试逐次等待上传请求，连续点击在同一轮执行。个人主页手动同步仍读取一次，[待核验会话](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/account/AccountStoreTest.kt)恢复后也读取一次。

### 04.2 / 04.5 双端原生界面实机补验通过

2026-12-25，macOS，小米 `M2102K1C`（Android 14）与 `iPhone 11 Pro`（iOS 18.1.1），`lazynotes-dev`。

- **游客合并与跨端同步**：在 `iPhone 11 Pro` 游客态新建带标签笔记 `#实机验证 ios游客笔记`，登录账号 A（UID `2136302281967009792`）弹出游客合并确认弹窗；先点拒绝确认不混入、退出后原游客笔记仍在；重登确认合并后自动上传，Android 端拉取收到同一条笔记与标签。白盒查库确认双端笔记、标签、关联、`sync_cursors`（`serverSeq = 5`）一致，待发 `sync_operations` 为 0，iOS `guest` 空间已清理合并源。
- **断网写入、失败标记、网络恢复与回前台唤醒（04.2 / 04.5）**：在原生界面断网写入 `android 离线笔记`、`离线笔记测试` 等笔记，确认气泡显示红色感叹号、个人主页展示离线/失败状态，离线冷启动保留本地空间与未同步操作；恢复网络后同步完成且感叹号消失，另一端回前台拉取同步一致（白盒核对双端游标推进至 `serverSeq = 7`、待发操作清空为 0，无重复笔记）。
- **切号隔离与草稿清理（04.2 / 04.5）**：账号 A 保留未发送草稿退出返回游客态、切换账号 B 并行同步后，确认无旧账号草稿、笔记、标签或同步标记残留；体验版免费套餐锁定单用户「最大会话数 = 1」的同账号互踢约束已归档至 [02 账号验证记录](../02-account/tasks.md) 与 `README.md`。

### 04.1 / 04.5 补记：接入游客合并确认弹窗与前台/网络恢复唤醒

下文记录当时的弹窗实现。六表 v1 已移除源变化二次确认，按确认事务读取的内容迁入。

2026-12-25，macOS。新增 `GuestMergeController` 与 `GuestMergeDialogState` 挂入 `AccountStore`，双端根视图监听 `guestMergeDialog`（置于 `sessionKey` 重建边界之外），覆盖确认合并并立即唤醒同步、拒绝保留、源变化复核（`reviewRequired`）与写入失败重试。双端接入回到前台与断网恢复时调用 `accountStore.requestSync()`（Android `AccountSyncEffect`、iOS `NetworkSyncMonitor`）。`v03GuestMergePromptLifecycle` 在 Android 16 模拟器通过（150/150），`AuthScreenTest` 中弹窗交互通过（36/36）。双端真实账号端到端补验待联调。

### 04.5 云端失败提示与重试

2026-12-25，macOS。时间线按空间订阅失败笔记，已落库的笔记保留编辑能力。本地写入失败仍用箭头重试；云端上传失败使用红色感叹号，点击唤醒原队列。个人主页显示当前会话的同步状态，拉取失败不标记具体笔记。登录代次变化时重建导航和页面订阅，时间线、标签、检索及统计使用同一账号空间。

- 共享层 Android 主机测试 101 项通过，跳过 3 项真实网关测试。小米 Android 14 运行 142/142，iPhone 11 Pro iOS 18.1.1 运行 139/139。覆盖上传失败与恢复、相同笔记 ID 的跨账号隔离、本地失败与同步失败分离、旧会话进度迟到、手动请求及非目标行复用。
- Android Debug 构建和 11 项单元测试通过，已渲染并检查保存与同步状态的浅色、深色 Compose Preview。小米单独运行 `retryTargetsFailedRowOnly` 通过，两类按钮分派不同事件。小米系统拦截整套 UI 测试的后台启动，改用 Android 模拟器全量运行 31/31 通过。
- iOS Debug 构建通过，真机恢复 Debug 应用后 TS13 与 ST08 通过。登录入口仍隐藏，本轮未用原生界面操作真实账号，未调整正式发布配置。

### 04.4 同账号双端真机验收

2026-12-25，小米 M2102K1C（Android 14）和 iPhone 11 Pro（iOS 18.1.1）用同一临时账号分别登录上海开发环境。临时测试入口使用独立 Room 库、真实认证及 syncPush / syncPull，按服务端序号控制出队顺序。以 100 和 9000 毫秒模拟编辑时间差，未改系统时钟。未覆盖原生界面、自动后台调度或网络恢复。

安卓先创建 1 个标签和 6 条笔记（序号 1–7）。两端各自在本地编辑或删除后分批上传。表内括号为操作 ID 前 8 位。

| 笔记 | 先上传 | 后上传 | 两端最终结果 |
| --- | --- | --- | --- |
| a | 安卓快钟 10（d17dffe6） | iOS 慢钟 14（fea7ed88） | iOS |
| b | iOS 慢钟 8（f08a99fc） | 安卓快钟 17（8dc7e1e3） | 安卓 |
| c | 安卓慢钟 11（22893ea6） | iOS 快钟 15（618d8ddb） | iOS |
| d | iOS 快钟 9（298476d4） | 安卓慢钟 18（3f5bcbd4） | 安卓 |
| e | 安卓删除 12（92c746c3） | iOS 编辑返回删除 12（e02e3759） | 已删除 |
| f | 安卓编辑 13（734d1181） | iOS 删除 16（b8bb9886） | 已删除 |

首次同时启动时 iOS 测试进程被系统终止，改为序号 7 后启动 iOS。第二轮发现迟到编辑复用删除序号，修正等待条件后重跑。最终安卓重放全部 13 个操作，iOS 重放 e 的迟到编辑，均取得原回执。两端各剩 4 条，无副本、无删除笔记关联、无待发操作，继续拉取为空。管理端核对 19 条回执、最高序号 18、4 条有效笔记和 2 条删除记录。按临时 UID 清理后回查笔记、标签、回执、计数器和账号均为 0。已恢复 iOS Debug 应用。

### 04.4 时钟偏差与删除重放（自动化部分）

2026-12-25，macOS，基于 `c40203e`。云函数本地测试 23/23，Android 模拟器 140/140，iPhone 17 模拟器（iOS 27.0）137/137。Android 主机测试 99 项通过，跳过 3 项真实网关测试。

- [上传测试](../../../../cloudfunctions/test/syncPush.test.js) 用内存事务交换两端时钟、上传顺序和删除顺序，共 8 种组合。校验后成功的编辑覆盖前一版，重放原操作返回旧回执，删除后仅保留一条无正文和标签引用的删除记录。
- [拉取测试](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/SyncPullContract.kt) 用独立 Room 空间模拟两个副本。编辑回执序号为 3 和 4，两个空间均显示慢钟的版本 4。删除序号 5 后重置游标、重放旧页，笔记、关联和待发操作均为空。
- iOS 使用[已启动模拟器](../../../../shared/README.md#构建与测试)运行，包含钥匙串读写、轮换及清除。首次尝试时小米设备拒绝安装测试包，iPhone 11 Pro 离线。
- 同日真机复测。小米 M2102K1C（Android 14）通过 AndroidJUnitRunner 运行 140/140，iPhone 11 Pro（iOS 18.1.1）运行签名的 iosArm64 测试程序 137/137。重新安装当前 Debug 应用后，启动参数 `-checkTimelineStore` 验证 TS13、ST08 均通过，随后正常启动应用。两台设备分别使用独立测试数据，未修改系统时间，同账号联调见上方真机验收。

### 04.3 增量分页与事务落库

2026-12-25 标签一致性回归。云函数本地测试 22/22 通过，Android 主机测试 99 项通过、跳过 3 项真实云端测试，Android 11 x86 模拟器 139/139 通过。iOS 已注册相同用例，Windows 未运行。

- [标签契约](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/PullTagContract.kt) 覆盖分页期间删除和解绑、同名标签重开库后分别改名与删除、名称释放顺序、标签管理与查询去重。远端应用不产生上传操作。
- [迁移契约](https://github.com/a2open/LazyNotes/blob/19fe5d55f5b1986d5875646eb155e5c7a10b3310/shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/MigrationContract.kt) 验证 Room v3 升级到 v4 仅调整索引，保留笔记、标签关联、原待发操作及拉取游标。

2026-12-25，Windows，基于 `e116b35`。上海开发环境新增 `syncPull`（Nodejs20.19，`index.pull`，20 秒）。`notes`、`tags` 均已回查 `uid_seq_entity` 索引。

- 云函数测试 21/21 通过。[分页测试](../../../../cloudfunctions/test/syncPull.test.js) 覆盖同序号跨集合与同集合边界、账号隔离、读取期间的新写入、删除字段裁剪和失效游标。
- 开发环境首次从空游标每页拉两条时遗漏序号 2。修正多列排序被覆盖的问题后，按每页 1、2、3、20 条分别读取，均与管理端结果 `2, 3, 7, 8, 12, 13, 20` 一致。另一账号伪造 UID 仍只得到空列表，未登录请求返回 HTTP 401。
- 共享层 `:shared:testAndroidHostTest` 102/102 通过，无跳过。登录、上传和[拉取](../../../../shared/shared/src/androidHostTest/kotlin/com/lazynotes/shared/sync/CloudBasePullLiveTest.kt) 均使用真实网关。序号 2 的笔记提前取得序号 3 的标签，下一页仍按主列表游标读取改名记录。验证删除、空页和超前游标重置。
- Android 11 x86 临时模拟器通过 AndroidJUnitRunner 执行 133/133。[共享契约](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/SyncPullContract.kt) 验证重开库、请求中断重试、页间本地写入、旧页重放、缺失引用回滚、标签顺序及删除、旧编辑清理和远端落库不回传。iOS 已注册相同用例，Windows 未运行。
- 两个临时账号和 52 条测试记录已删除，五个集合回查为空。双端实机冲突验收另见 04.4。

### 04.2 上海开发环境联调

2026-12-25，Windows，部署 `syncPush`（Nodejs20.19，`index.push`，20 秒），保留 `checkAccountAccess`。以下结果来自真实网关和 PG Document。

- 首轮不同操作取得相同序号 3，管理端回查确认三条独立回执同序号。改为事务开始先写同账号的 `gate-<uid>` 文档，再读冻结状态、回执和计数器。更新函数时显式指定入口，复查状态为 Active。
- 修复后三轮各发出 8 个请求，其中一个操作重复提交 3 次。每轮 6 个不同操作均获得独立序号，重复请求返回同一回执。两账号复用相同操作和笔记 ID，各自从 1 开始。伪造请求体 UID 未改变归属。标签和笔记共用序号，重放序号 1 后笔记仍为序号 18 的最新版本。
- `:shared:testAndroidHostTest --tests "*CloudBase*LiveTest" --rerun` 两项均通过，无跳过。覆盖登录续期、Ktor [并发上传与删除重放](../../../../shared/shared/src/androidHostTest/kotlin/com/lazynotes/shared/sync/CloudBasePushLiveTest.kt)。管理端确认删除后无正文与标签引用。
- 限定临时账号的探测函数使用与注销相同的写入顺序模拟冻结。另一个账号调用被拒。冻结期间 5 次上传和冻结后 1 次上传均返回 REAUTHENTICATE，最高序号保持 13。未执行正式注销流程。
- 未登录调用返回 HTTP 401。五个集合均为 ADMINONLY，普通账号逐个直读直写均返回 HTTP 403。探测函数、两个临时身份和 43 条测试记录已清理，五个集合回查均为空。

### 04.2 上传与账号调度

2026-12-25，Windows，基于 `06773e9` 的工作区。

- 云函数 Node 测试 19/19 通过。[上传测试](../../../../cloudfunctions/test/syncPush.test.js) 使用内存事务，覆盖同账号并发重放、后续成功编辑不回退、跨账号同 ID、删除优先、冻结与首个回执写入失败回滚。
- 共享层 `:shared:testAndroidHostTest` 99 项通过，未提供测试账号，跳过 1 项 `CloudBaseLiveTest`。Ktor 模拟网关验证路径、令牌、错误 UID、操作 ID、序号与拒绝响应。虚拟时间验证回执丢失超时。
- `:shared:packageAndroidDeviceTest` 构建后在 Android 11 x86 临时模拟器运行 AndroidJUnitRunner，128/128 通过。[上传恢复](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/SyncPushContract.kt) 和[会话切换](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/PushSessionContract.kt) 使用真实临时 Room 库和可控响应，覆盖断网后手动唤醒、连续点击、关库重开、在途删除、远端删除、旧令牌迟到拒绝和切号。
- 以上为部署前本地验证。iOS 已注册同组测试，Windows 未运行。当前后台上传限应用作用域，平台调度与重试界面待接入。

### 04.2 续期与切号回归

2026-12-25，Windows，Android 主机测试 99 项通过，跳过 2 项真实云端测试。Android 11 x86 临时模拟器全量 130/130 通过。iOS 已注册同组测试，Windows 未运行。

- [上传认证](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/PushAuthenticationContract.kt) 用模拟网关分别验证 HTTP 401 触发续期、在途续期遇到 401。新令牌沿用原操作 ID，明确拒绝账号后清理凭据并保留待发操作。
- [在途切号](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/sync/PushSessionContract.kt) 在 A 请求挂起时切到 B，验证 A 取消后 B 才发送，再次登录 A 时恢复原操作。

### 04.1 共享层合并与恢复（历史批次方案）

以下验证针对原批次表和源记录映射。当前六表 v1 已改用[单事务合并与账号队列恢复](../../../architecture/v0.3.md#游客确认合并)。

2026-12-24，Windows，基于 `d407b23` 的工作区。共享层 `:shared:testAndroidHostTest` 97 项通过，1 项 `CloudBaseLiveTest` 跳过。使用 `:shared:packageAndroidDeviceTest` 构建测试包，在 Android 11 x86 临时模拟器上通过 AndroidJUnitRunner 全量运行，123/123 通过。

- [GuestMergeContract](https://github.com/a2open/LazyNotes/blob/19fe5d55f5b1986d5875646eb155e5c7a10b3310/shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/GuestMergeContract.kt) 覆盖拒绝后账号 50 条、游客 20 条，重复确认后账号 70 条，同名标签复用。接收 7 条笔记回执后重开库，另一账号无法迁入剩余源。原账号复用余下 13 条操作和映射，逆序回执后批次完成。
- 验证同 UID 重新登录、标签改名和数量变化使旧预览失效，冻结后编辑或删标签保留游客源。第二条入队故障时整批回滚。
- 回执由测试模拟。已注册 iOS 同组测试，Windows 未运行。待接入双端确认与复核界面、真实云端推拉及会话自动切换后补验端到端流程。
