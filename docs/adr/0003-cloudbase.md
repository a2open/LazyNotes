# 选用 CloudBase 作为云端服务

**已选型（v0.3 已完成联调）。** v0.3 采用腾讯云 CloudBase 托管身份认证、文档型数据库、云函数和私有头像存储。选择依据是 Android 与 iOS 能通过共享 HTTP 接口访问同一服务，并可在服务端用事务处理跨设备并发。代价是需要维护少量 Node.js 云函数、权限规则和数据索引。

## 职责边界

- KMP 共享层计划使用 Ktor 调用[身份认证](https://docs.cloudbase.net/http-api/auth/auth-sign-up)和[云函数 HTTP API](https://docs.cloudbase.net/http-api/functions/云函数)。平台安全存储会话凭据。游客离线使用 Room，无需创建云端匿名账号。
- [邮箱验证](https://docs.cloudbase.net/http-api/auth/auth-send-verification)后注册，日常使用邮箱和密码登录。以稳定用户 ID 区分空间。退出保留云端数据，[注销](https://docs.cloudbase.net/http-api/auth/user-delete-me)需重新验证身份，单独验证应用数据和文件的清理。
- 客户端只使用用户会话，不分发[管理员密钥](https://docs.cloudbase.net/http-api/basic/apikey)。云函数从已验证的身份确定账号，禁止客户端绕过函数直接改写同步数据。用[服务端事务](https://docs.cloudbase.net/database/transaction)保证操作去重、删除检查、版本分配和写入同时生效。

## 接入前验证

阶段 02 先在隔离环境核对邮件投递、费用、配额和事务限制，执行 [v0.3 联调实验](../architecture/v0.3.md#真实服务接入前的验证)。阶段 04 验证双端同步，阶段 05 记录真实环境结果。图片笔记按[版本规划](../roadmap.md)顺延至 v0.6。若关键实验失败，保留离线路径并重新评估方案。
