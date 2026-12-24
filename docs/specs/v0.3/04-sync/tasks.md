# v0.3 · 04 游客合并与跨端同步任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [x] 04.1　实现合并批次与源记录映射（共享层）
- [ ] 04.2　接入 syncPush，按账号串行协调后台与手动同步，覆盖断网、重连、进程重启、超时丢回执及连续点击
- [ ] 04.3　接入 syncPull，实现增量分页和事务应用
- [ ] 04.4　交换两端设备时间与上传顺序验证 A03
- [ ] 04.5　接入气泡与个人主页，区分本地保存失败和云端失败

## 验证记录

### 04.1 共享层合并与恢复

2026-12-24，Windows，基于 `d407b23` 的工作区。共享层 `:shared:testAndroidHostTest` 97 项通过，1 项 `CloudBaseLiveTest` 跳过。使用 `:shared:packageAndroidDeviceTest` 构建测试包，在 Android 11 x86 临时模拟器上通过 AndroidJUnitRunner 全量运行，123/123 通过。

- [GuestMergeContract](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/GuestMergeContract.kt) 覆盖拒绝后账号 50 条、游客 20 条，重复确认后账号 70 条，同名标签复用。接收 7 条笔记回执后重开库，另一账号无法迁入剩余源。原账号复用余下 13 条操作和映射，逆序回执后批次完成。
- 验证同 UID 重新登录、标签改名和数量变化使旧预览失效，冻结后编辑或删标签保留游客源。第二条入队故障时整批回滚。
- 回执由测试模拟。已注册 iOS 同组测试，Windows 未运行。待接入双端确认与复核界面、真实云端推拉及会话自动切换后补验端到端流程。
