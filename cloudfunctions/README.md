# LazyNotes 云函数

## 会话检查

`checkAccountAccess` 是 Node.js 20 事件函数，入口为 `index.main`。请求体为空对象。调用时由 CloudBase 网关验证用户令牌，函数用运行时临时凭据调用 `DescribeUserList`，按会话 UID 精确查询当前环境。执行角色需要该查询权限。每次请求都会查询，不缓存成功结果。

| 响应 | 共享层处理 |
| --- | --- |
| `ACTIVE`、`uid` 和可选的 `email` | UID 匹配后确认会话并恢复展示邮箱 |
| `REAUTHENTICATE` | 停止同步，清除内存中的昵称，重新登录前不再接受本代次的成功响应 |
| `UNAVAILABLE`、未知响应或网络失败 | 保留本地账号，暂停同步，待后续重试 |

该接口只检查会话。后续业务函数须在各自的部署包内复用 `withActiveAccount`，将业务操作放进回调，只使用回调传入的 UID。禁止把客户端提交的 UID 或检查结果作为授权依据。注销与并发写入的事务约束见[架构说明](../docs/architecture/v0.3.md)。

## 注销冻结

部署前在 PG Document 创建 `account_freezes`，通过集合基础权限或 `ModifyDatabaseACL` 设置 `ADMINONLY`。以普通用户令牌确认直接读写被拒绝。每次检查先读取以 UID 为主键的冻结文档，只有明确返回文档不存在才继续查询身份。

注销流程完成二次验证后，由可信服务端用已验证的 UID 调用 `freezeAccount(db, uid)`，等待写入成功再清理数据和删除身份。失败重试保留冻结记录。该方法没有公开调用入口，当前检查函数也不接受客户端发起冻结。管理端单独修改账号状态有传播延迟，不能代替这一步。

## 验证与部署

在仓库根目录运行以下命令。部署前先确认 CLI 所选环境，部署后用临时外部账号检查正常、冻结、恢复、删除四种状态，并清理测试账号。

```powershell
node --test cloudfunctions/test/access.test.js
$envId = (Get-Content .cloudbase/project.json | ConvertFrom-Json).envId
tcb.cmd fn deploy checkAccountAccess --dir ./cloudfunctions/checkAccountAccess --runtime Nodejs20.19 --install-dependency true -e $envId
```
