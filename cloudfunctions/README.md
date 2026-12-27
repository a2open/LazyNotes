# LazyNotes 云函数

## 会话检查

`checkAccountAccess` 是 Node.js 20 事件函数，入口为 `index.main`。请求体为空对象。调用时由 CloudBase 网关验证用户令牌，函数用运行时临时凭据调用 `DescribeUserList`，按会话 UID 精确查询当前环境。执行角色需要该查询权限。每次请求都会查询，不缓存成功结果。

| 响应 | 共享层处理 |
| --- | --- |
| `ACTIVE`、`uid` 和可选的 `email` | UID 匹配后确认会话并恢复展示邮箱 |
| `REAUTHENTICATE` | 停止同步，清除内存中的昵称，重新登录前不再接受本代次的成功响应 |
| `UNAVAILABLE`、未知响应或网络失败 | 保留本地账号，暂停同步，待后续重试 |

该接口只检查会话。后续业务函数须在各自的部署包内复用 `withActiveAccount`，将业务操作放进回调，只使用回调传入的 UID。禁止把客户端提交的 UID 或检查结果作为授权依据。注销与并发写入的事务约束见[架构说明](../docs/architecture/v0.3.md)。

多端同时在线需在 CloudBase 控制台「身份认证 → Token 管理」将「最大会话数」从默认值 `1` 调大（建议 `5`–`10`，仅对修改后新登录的会话生效；免费体验版套餐受限锁定为 `1`，无法调大，正式多端在线需升级套餐）；客户端所有 `/auth/v1/*` 请求统一携带本地持久化且不参与云备份的 `x-device-id`，避免同设备重复登录耗尽名额。

## 账号上传

`syncPush` 使用 [checkAccountAccess](checkAccountAccess/index.js) 同一部署目录的独立事件入口 `index.push`。会话检查仍使用 `index.main`。上线前需创建并限制 `notes`、`tags`、`sync_operations`、`sync_counters`、`account_freezes` 仅管理端读写，验证普通用户不能直接访问。注销流程也依赖 `sync_counters`，必须先建集合。

- 请求仅包含 `opId`、`entityType`（NOTE 或 TAG）、`entityId`、`action`（UPSERT 或 DELETE）及 `payload`。删除载荷为空。UID 取自运行时，文档键由 UID 和对象或操作 ID 共同生成。
- 按 [04.6 输入规则](../docs/specs/v0.3/04-sync/spec.md#同步失败隔离)校验正文与标签。部署目录锁定 `unicode-segmenter` 以匹配 KMP 的 Unicode 17 字素计数。更新依赖时用目标 Node.js 版本复验千字边界。
- [上传事务](checkAccountAccess/syncPush.js) 再查冻结记录，按账号和操作 ID 去重。账号计数器、对象和无正文回执一起提交。冻结事务覆盖同一计数器，保留冻结标志，阻止并发写入。已删除对象收到新编辑时沿用删除序号。
- 成功响应包含 `access=ACTIVE`、`uid`、`opId`、`serverSeq`、`deleted`。只有匹配的回执才允许出队。`INVALID` 仅在 `uid` 和 `opId` 匹配且 `reason` 为 `CONTENT_REJECTED`（内容拒绝）或 `OP_ID_CONFLICT`（操作 ID 冲突）时隔离。缺失或未知原因沿用原操作重试。新回执保存规范化载荷摘要，旧回执仍按对象类型、对象 ID 和动作核对。`UNAVAILABLE` 表示暂时不可用，`REAUTHENTICATE` 要求重新登录。
- 上海开发环境已通过[真实上传联调](../docs/specs/v0.3/04-sync/tasks.md)。PG Document 并发读后覆盖可能产生重复序号。上传与冻结必须先写 `sync_counters` 的 `gate-<uid>` 文档，再读取账号状态及计数器。该文档不参与序号计算。
- 新建和更新 `syncPush` 时都要显式传入 `handler=index.push`，部署后核对入口和实际回执。省略时工具可能重置为 `index.main`，只检查身份。真实上传回归需显式设置 `LAZYNOTES_TEST_PUSH=1` 和 `LAZYNOTES_TEST_ENV`、`LAZYNOTES_TEST_EMAIL`、`LAZYNOTES_TEST_PASSWORD`。仅使用可清理的临时账号，测试后按 UID 清理操作、计数器、对象与冻结记录。

## 增量拉取

`syncPull` 使用与上传相同的部署目录，入口为 `index.pull`。创建与更新都要显式指定入口。开发环境已为 `notes` 和 `tags` 建立 `uid_seq_entity` 非唯一升序索引，字段依次为 `uid`、`serverSeq`、`entityId`。

- 请求传 `cursor` 和 `limit`（1 至 20，默认 20）。首个游标为空，之后传上一页末条的 `serverSeq`、`entityType` 和 `entityId`。账号来自运行时。超前游标返回 `RESET`，客户端只清除当前账号游标并从头读取。
- `ACTIVE` 响应携带 `uid`、`changes`、`tags` 和 `hasMore`。主列表以查询开始时的账号最大序号为上限，删除记录不附带正文。补充标签读取引用 ID 的最新状态，可能提前包含上限之后的改名或删除。只有主列表参与分页和游标推进。
- 开发环境中连续调用两次 `orderBy` 曾导致按 ID 截断而漏读。先按序号查询，只有跨页同序号组才单独按 ID 查该组。回归时设置 `LAZYNOTES_TEST_PULL=1`，使用与上传测试相同的临时账号配置，结束后按 UID 清理。

## 个人资料与私有头像

`userProfile` 使用与会话检查相同的部署目录，事件入口为 `index.profile`（创建与更新须显式指定 `handler=index.profile`）。所有操作均通过 `withActiveAccount` 按运行时 UID 授权，写入事务先写 `sync_counters/gate-<uid>` 并复查 `account_freezes`，与注销冻结串行化。

- `{"action":"get"}`：读取 `profiles/{uid}`，对归属当前账号的 `avatarFileID`（`cloud://<envId>.<bucket>/avatars/<uid>/<file>`）通过 `getTempFileURL` 返回短期签名下载 URL，供客户端下载到本地私有缓存目录展示。
- `{"action":"updateNickname","nickname":string|null}`：规范化首尾空白并校验扩展字素簇长度 ≤ 24，写入 `profiles/{uid}` 并保留现有 `avatarFileID`。
- `{"action":"replaceAvatar","imageBase64":string}`：按 JPEG/PNG 文件头魔数与 ≤ 1 MB 上限校验，上传至私有路径 `avatars/{uid}/{uuid}.{jpg|png}`，事务更新 `profiles/{uid}.avatarFileID`；若事务失败或账号已被冻结，立即删除新上传的孤儿文件且不破坏旧头像；事务提交后再清理旧 `avatarFileID`，并与 `deleteAccountData` 的头像清理校验规则保持一致。

## 注销冻结

部署前在 PG Document 创建 `account_freezes`，通过集合基础权限或 `ModifyDatabaseACL` 设置 `ADMINONLY`。以普通用户令牌确认直接读写被拒绝。每次检查先读取以 UID 为主键的冻结文档，只有明确返回文档不存在才继续查询身份。

注销入口从运行时取得 UID 并完成邮箱二次验证。冻结和首个注销断点必须同事务提交。禁止先单独调用 `freezeAccount` 再启动注销，否则进度写入失败时账号可能已被冻结。冻结记录在身份删除后仍保留，旧会话不能恢复写入。

## 注销清理编排

[deleteAccount.js](deleteAccountData/deleteAccount.js) 提供编排逻辑。[运行时适配器](deleteAccountData/runtime.js) 使用云函数临时身份，仅按运行时 UID 操作。进度保存在 `account_deletions`，以 UID 为主键，集合权限设为 `ADMINONLY`。

1. 用户入口调用 `deleteAccount(identity, request, deps)`。身份来自运行时，客户端先请求 `{"action":"sendCode"}`，再请求 `{"action":"delete","verificationCode":"邮箱验证码"}`。续跑时验证码可为空。没有断点时先校验验证码，失败不会冻结账号。
2. [progress.js](deleteAccountData/progress.js) 用 `deps.db.runTransaction` 将冻结记录与 `FROZEN` 一起提交。后续事务读取最新进度，仅允许按顺序推进到 `DATA_CLEARED`、`AVATAR_CLEARED`、`COMPLETED`，并发迟到的请求沿用较新的进度。
3. 业务数据、私有头像及认证身份分别由 `clearBusinessData`、`clearAvatars` 和 `deleteIdentity` 清理。外部操作放在事务外，可能因并发或写入回执丢失而重放，适配器必须支持重复执行。只有明确确认目标认证身份已不存在时才映射为 `IDENTITY_NOT_FOUND`，其余失败保留断点。
4. 仅服务端调度任务调用 `retryPendingDeletions(deps, afterUid)`，每次最多处理 20 个未完成账号。将返回的 `nextCursor` 传给下一批，空页返回 `null`，下一轮从头扫描以重试之前失败的账号。单账号恢复入口 `resumeDeletion` 只接受已提交的断点。两者均不得直接暴露给客户端。

部署两个 Node.js 20 事件函数，源码均取自 deleteAccountData，云端安装依赖。用户入口 `deleteAccountData` 指向 `index.main`。注销补偿函数 `retryAccountDeletions` 指向 `index.retry`，仅配置一个定时触发器 `retryAccountDeletionsDaily`，每天北京时间 00:00 执行一次（Cron `0 0 0 * * * *`）。禁止给客户端配置补偿入口。执行角色需具备 DescribeUserList、DeleteUsers 及对应数据库、存储操作权限。环境 ID 与密钥不接受外部传入。

- 部署前创建 account_deletions、deletion_challenges 和 profiles，均设 ADMINONLY，并确认原有同步集合与 account_freezes 同样受限。deletion_challenges 按 UID 记录绑定邮箱、服务端挑战 ID 与时间，五分钟后失效，成功清理时移除。不要记录验证码、令牌或完整请求。
- 冻结后按 uid 分页清理 notes、tags、sync_operations、sync_counters 和注销挑战。profiles 以 UID 为文档 ID，私有头像字段约定为 avatarFileID，路径为 avatars/UID/文件名（由 `userProfile` 写入并保持路径归属校验一致），遇到无法验证的头像引用时中止，不能删除任意路径。冻结和完成断点保留用于阻止旧令牌和幂等重试。
- 改密由客户端通过 [重新认证](https://docs.cloudbase.net/http-api/auth/user-reauthenticate) 和 [修改密码](https://docs.cloudbase.net/http-api/auth/user-update-password) 直接调用认证服务。注销通过 [发码](https://docs.cloudbase.net/http-api/auth/auth-send-verification) 和服务端校验挑战确认邮箱归属，最后调用 [DeleteUsers](https://cloud.tencent.com/document/api/876/127960)，回查确认身份已不存在。

## 验证与部署

在仓库根目录运行以下命令。部署前先确认 CLI 所选环境，部署后用临时外部账号检查正常、冻结、恢复、删除四种状态，并清理测试账号。

```powershell
npm ci --prefix cloudfunctions/checkAccountAccess
node --test (Get-ChildItem cloudfunctions/test/*.test.js).FullName
$envId = (Get-Content .cloudbase/project.json | ConvertFrom-Json).envId
tcb.cmd fn deploy checkAccountAccess --dir ./cloudfunctions/checkAccountAccess --runtime Nodejs20.19 --install-dependency true -e $envId
tcb.cmd fn deploy userProfile --dir ./cloudfunctions/checkAccountAccess --runtime Nodejs20.19 --install-dependency true -e $envId
# 注意：创建或更新 userProfile 后在控制台/参数中确认入口 handler 为 index.profile。
```
