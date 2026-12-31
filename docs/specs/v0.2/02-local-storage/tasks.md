# LazyNotes v0.2 · 第二阶段 · 标签存储与组合查询开发任务

[功能规格](spec.md) · [实施计划](plan.md) · [版本架构](../../../architecture/v0.2.md) · [PRD](../../../PRD.md) · [上阶段任务](../01-foundation/tasks.md)

**状态**　DBT01–DBT05 已完成。DBT06 尚缺 iOS 规模测量与完整回归。

## 开发与验证

- [x] **DBT01（BL05）**　冻结 v1 升级样本与字段对照，搭建两端真实临时文件测试，先验证旧库可重开。
- [x] **DBT02（DBT01）**　新增实体、索引、迁移和 schema v2，执行 DB01 及迁移失败保护检查。
- [x] **DBT03（DBT02）**　完成原子新建、替换、编辑保留关联、删除清理与时间线观察，执行 DB02–DB03。
- [x] **DBT04（DBT03）**　实现数量观察、改名冲突和删除数量复核，执行 DB04、DB08。
- [x] **DBT05（DBT02）**　实现组合查询与全量标签装配，用固定数据执行 DB05–DB07 并记录查询计划。
- [ ] **DBT06（DBT04、DBT05）**　双端运行 DB01–DB09 和 v0.1 仓储回归，记录重开、故障以及规模测量结果。

## 验收记录

2026-12-21，基于 `3cfc9ef` 的 0.2.0-SNAPSHOT 工作区。Windows x64、JBR 25、Android TV API 30 x86 临时模拟器。以下结果仅代表 Android，未覆盖 API 26、手机真机或 iOS 运行。

- shared/ 执行 `./gradlew :shared:assembleAndroidDeviceTest :shared:check :shared:compileKotlinIosArm64 --offline` 成功。主机 34 项通过，iOS 真机与模拟器 Kotlin 主代码、模拟器测试代码编译通过。Windows 跳过模拟器链接和运行。macOS 尚需执行 `./gradlew :shared:iosSimulatorArm64Test`。
- 离线缺少 UTP gradle-work-action 32.5.3，connectedAndroidDeviceTest 未能启动。使用 adb 安装 Gradle 构建的 shared-androidTest.apk，执行 `adb shell am instrument -w com.lazynotes.shared.test/androidx.test.runner.AndroidJUnitRunner`，50 项通过，包含 S01–S08、DB01–DB08 与规模测试。androidApp/ 执行 `./gradlew :app:assembleDebug --offline` 成功。
- [v1](https://github.com/a2open/LazyNotes/blob/eaf243ce01805cfc2afe15135e19ea57391c262c/shared/shared/schemas/com.lazynotes.shared.notes.NotesDatabase/1.json) 与 [v2](https://github.com/a2open/LazyNotes/blob/eaf243ce01805cfc2afe15135e19ea57391c262c/shared/shared/schemas/com.lazynotes.shared.notes.NotesDatabase/2.json) 的 notes 定义相同，生成迁移仅增加两表两索引。旧库为按 v1 导出结构构造的真实 SQLite 文件，使用虚构数据，未使用历史用户文件。

### 仓储接口整理与旧版本文件复测

Android 主机 34 项、API 30 模拟器 52 项通过，应用 Debug 构建及 iOS Kotlin 编译通过。S03 另验证新建时拒绝携带已提交标签的笔记和非法标签名。

[DB01 历史文件](https://github.com/a2open/LazyNotes/blob/eaf243ce01805cfc2afe15135e19ea57391c262c/shared/shared/src/androidDeviceTest/resources/notes-v1-3cfc9ef.db) 由基准提交 `3cfc9ef` 的 Android 共享层在临时库中生成，仅含虚构数据。复现时用旧版 Room 仓储在创建时间 10 ms 连续插入 7 条，保留第 3 条 a 和第 7 条 b（「同毫秒」），其余逐条插入后删除。将 a 编辑为「旧文」加换行和「#词」，更新时间 20 ms。关闭数据库后保留主文件。

设备测试每次复制样本，与手工建库场景共用 [verifyV1Upgrade](https://github.com/a2open/LazyNotes/blob/eaf243ce01805cfc2afe15135e19ea57391c262c/shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/MigrationContract.kt)（v0.3 重新定版六表 v1 后已归档移除），验证中断回滚、重试、追加同毫秒笔记及重开后的序号。历史文件测试目前仅在 Android 运行。

### 规模测量（优化前）

[测试样本](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/SearchScale.kt)全部含 Bike，每两条含工作，每五条含灵感，交集占 10%。单次记录，组合查询先执行。取消耗时为全量查询启动约 5 ms 后调用 cancelAndJoin 的等待时间。

| 条数 | 关键词与双标签首批 | 无条件首批 | 取消等待 |
| --- | --- | --- | --- |
| 1,000 | 21.2 ms | 60.0 ms | 23.1 ms |
| 10,000 | 74.5 ms | 125.7 ms | 71.4 ms |

两组查询计划均使用创建时间复合索引、按标签反查的覆盖索引及关联主键，分组与标签位置排序使用临时 B 树。模拟器结果不足以决定分页或全文索引。第三阶段仍需隔离取消后迟到的结果。

### 拆分正文与标签查询后的复测

2026-12-21，Android TV API 30 x86 模拟器，主机 34 项、设备 51 项通过。新增 [DB09](../../../../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/notes/NoteReadContract.kt) 在驱动层统计正文列读取次数。规模测试另核对按关键词分批加载与无条件扫描的完整结果是否一致，包括每条笔记的标签顺序和未分类记录。

下表为单独运行规模测试三次的中位数。全量读取直接扫描关联表，1 万条全量首批较全部按 ID 分批的中间方案（303.9 ms）缩短。组合查询耗时高于优化前的单次记录，样本不足以推断真机差异。未测量峰值堆内存。

| 条数 | 关键词与双标签首批 | 无条件首批 | 取消等待 |
| --- | --- | --- | --- |
| 1,000 | 27.2 ms | 52.8 ms | 5.8 ms |
| 10,000 | 96.2 ms | 117.7 ms | 28.6 ms |

### 功能场景

| 场景 | 提交与环境 | 结果、证据及缺口 |
| --- | --- | --- |
| DB01 | API 30 模拟器 | 按 v1 JSON 建库，迁移中断后完整回滚，再次升级、重开及序号验证通过 |
| DB02 | API 30 模拟器 | 大小写复用、计数、编辑保留字面正文及标签通过 |
| DB03 | API 30 模拟器 | 解绑、删除级联、零关联清理、旧 ID 拒绝通过 |
| DB04 | API 30 模拟器 | 冲突、改名实时通知和删除保留正文通过 |
| DB05 | API 30 模拟器 | 同毫秒倒序、字面检索、编辑和删除通过 |
| DB06 | API 30 模拟器 | 多标签交集、完整标签、日期及未分类通过 |
| DB07 | API 30 模拟器 | 半开日期边界和编辑不改变创建日通过 |
| DB08 | API 30 模拟器 | 第二条关系写入故障回滚、读取重试与数量复核通过 |
| DB09 | API 30 模拟器 | 48,000 字正文关联 20 个标签，时间线和单标签检索各读取一次正文，标签完整有序 |

### 2026-12-21 macOS 复核（5d0f686）

本地旧报告仅含 2026-12-19 的 8 个 v0.1 用例，未计入本轮。使用 KSP 2.3.16 与 Room 3.1.0-rc01 在临时目录重新生成 v2 DAO、数据库及 1 → 2 自动迁移代码，schema 与仓库一致。模拟器 arm64 测试程序已链接，包含 S01–S08、DB01–DB09、规模测量与 ST08 共 19 个 IosNotesTest 用例。启动失败，未取得真实文件测试或规模耗时结果，DBT06 保持未完成。

Gradle 守护进程创建套接字受限，Xcode 的共享层构建脚本未完成。CoreSimulatorService 拒绝连接。

后续本地 IosNotesTest XML 记录了 18 项，S01–S08、DB01–DB09 共 17 项通过，st08Organization 异常退出，未记录 searchScale。待重新执行完整套件。
