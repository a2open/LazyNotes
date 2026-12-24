# v0.3 · 04 游客合并与跨端同步任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [x] 04.1　实现合并批次与源记录映射（共享层）
- [x] 04.2　实现 syncPush 事件入口和共享层按账号串行上传，覆盖断网、重连、进程重启、超时丢回执及连续点击（本地验证）
- [x] 04.2 云端联调　在开发环境以两个独立临时账号验证并发上传、冻结与上传交错、回执重放和账号隔离
- [ ] 04.2 双端补验　Android 和 iOS 实机切换会话，验证原生后台调度与网络恢复
- [ ] 04.3　接入 syncPull，实现增量分页和事务应用
- [ ] 04.4　交换两端设备时间与上传顺序验证 A03
- [ ] 04.5　接入气泡与个人主页，区分本地保存失败和云端失败

## 验证记录

### 04.2 上海开发环境联调

2026-12-25，Windows，部署 `syncPush`（Nodejs20.19，`index.push`，20 秒），保留 `checkAccountAccess`。以下结果来自真实网关和 PG Document。

- 首轮不同操作取得相同序号 3，管理端回查确认三条独立回执同序号。改为事务开始先写同账号的 `gate-<uid>` 文档，再读冻结状态、回执和计数器。更新函数时显式指定入口，复查状态为 Active。
- 修复后三轮各发出 8 个请求，其中一个操作重复提交 3 次。每轮 6 个不同操作均获得独立序号，重复请求返回同一回执。两账号复用相同操作和笔记 ID，各自从 1 开始。伪造请求体 UID 未改变归属。标签和笔记共用序号，重放序号 1 后笔记仍为序号 18 的最新版本。
- `:shared:testAndroidHostTest --tests "*CloudBase*LiveTest" --rerun` 两项均通过，无跳过。覆盖登录续期、Ktor [并发上传与删除重放](../../../../shared/shared/src/androidHostTest/kotlin/com/lazynotes/shared/notes/CloudBasePushLiveTest.kt)。管理端确认删除后无正文与标签引用。
- 限定临时账号的探测函数使用与注销相同的写入顺序模拟冻结。另一个账号调用被拒。冻结期间 5 次上传和冻结后 1 次上传均返回 REAUTHENTICATE，最高序号保持 13。未执行正式注销流程。
- 未登录调用返回 HTTP 401。五个集合均为 ADMINONLY，普通账号逐个直读直写均返回 HTTP 403。探测函数、两个临时身份和 43 条测试记录已清理，五个集合回查均为空。

### 04.2 上传与账号调度

2026-12-25，Windows，基于 `06773e9` 的工作区。

- 云函数 Node 测试 19/19 通过。[上传测试](../../../../cloudfunctions/test/syncPush.test.js) 使用内存事务，覆盖同账号并发重放、后续成功编辑不回退、跨账号同 ID、删除优先、冻结与首个回执写入失败回滚。
- 共享层 `:shared:testAndroidHostTest` 99 项通过，未提供测试账号，跳过 1 项 `CloudBaseLiveTest`。Ktor 模拟网关验证路径、令牌、错误 UID、操作 ID、序号与拒绝响应。虚拟时间验证回执丢失超时。
- `:shared:packageAndroidDeviceTest` 构建后在 Android 11 x86 临时模拟器运行 AndroidJUnitRunner，128/128 通过。[上传恢复](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/SyncPushContract.kt) 和[会话切换](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/PushSessionContract.kt) 使用真实临时 Room 库和可控响应，覆盖断网后手动唤醒、连续点击、关库重开、在途删除、远端删除、旧令牌迟到拒绝和切号。
- 以上为部署前本地验证。iOS 已注册同组测试，Windows 未运行。当前后台上传限应用作用域，平台调度与重试界面待接入。

### 04.2 续期与切号回归

2026-12-25，Windows，Android 主机测试 99 项通过，跳过 2 项真实云端测试。Android 11 x86 临时模拟器全量 130/130 通过。iOS 已注册同组测试，Windows 未运行。

- [上传认证](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/PushAuthenticationContract.kt) 用模拟网关分别验证 HTTP 401 触发续期、在途续期遇到 401。新令牌沿用原操作 ID，明确拒绝账号后清理凭据并保留待发操作。
- [在途切号](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/PushSessionContract.kt) 在 A 请求挂起时切到 B，验证 A 取消后 B 才发送，再次登录 A 时恢复原操作。

### 04.1 共享层合并与恢复

2026-12-24，Windows，基于 `d407b23` 的工作区。共享层 `:shared:testAndroidHostTest` 97 项通过，1 项 `CloudBaseLiveTest` 跳过。使用 `:shared:packageAndroidDeviceTest` 构建测试包，在 Android 11 x86 临时模拟器上通过 AndroidJUnitRunner 全量运行，123/123 通过。

- [GuestMergeContract](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/GuestMergeContract.kt) 覆盖拒绝后账号 50 条、游客 20 条，重复确认后账号 70 条，同名标签复用。接收 7 条笔记回执后重开库，另一账号无法迁入剩余源。原账号复用余下 13 条操作和映射，逆序回执后批次完成。
- 验证同 UID 重新登录、标签改名和数量变化使旧预览失效，冻结后编辑或删标签保留游客源。第二条入队故障时整批回滚。
- 回执由测试模拟。已注册 iOS 同组测试，Windows 未运行。待接入双端确认与复核界面、真实云端推拉及会话自动切换后补验端到端流程。
