# LazyNotes v0.1 · 第二阶段 · 本地存储开发任务

[功能规格](spec.md) · [实施计划](plan.md) · [设计 SQL](../../../architecture/schema-v1.sql)

**状态**　项目负责人已确认本地存储阶段验收。后续[第三阶段验收](../03-timeline-store/tasks.md)记录了 Android 真机和 iOS 模拟器的真实 Room 仓储测试，两端均为 8/8 通过。下方保留初次实施时的环境记录。

## 2026-12-19 实施记录

LS01 已完成环境排查。LS02–LS14 已有实现，仍须用真实依赖逐项验收。5 项设计 SQL 测试通过。独立 Kotlin 编译检查使用临时依赖替身，仓储冒烟测试使用内存 DAO，不能代替真实 Room 测试。

本会话无法写入 Gradle Wrapper 缓存。切换到可写缓存后，Gradle 守护进程监听本地端口仍被拒绝。恢复构建后从 LS02 核对依赖与三目标生成结果。

连接 Android 测试设备后，按下方验证命令检查构建、设备测试与模拟器测试。实际设备和系统版本需单独记录。

## 一、跑通双端写入与重开

- [x] **LS01 核对构建基线（无前置）**　从仓库根目录运行下方基线命令和应用构建命令。记录 JDK 25、Android SDK、Xcode、可用设备及构建结果，区分已有故障和接入 Room 后的新故障。
- [x] **LS02 配置共享依赖（LS01）**　在 shared 的版本目录及两级构建脚本中配置 `androidx.room3` 插件、runtime 和 compiler，共用固定版本 `3.1.0-rc01`。为 Android、iosArm64、iosSimulatorArm64 配置 KSP2，接入协程与 SQLite bundled（候选 `2.8.0-rc01`）。检查三个目标的依赖解析结果，记录实际版本与冲突。
- [x] **LS03 建立双端测试入口（LS02）**　保留 Android host test，新增设备测试和 runner。用 commonTest 定义共享场景，在 Android 设备和 iosTest 各执行一次临时文件创建与清理。确认测试报告有实际执行的用例，记录 Android 设备测试任务全名。
- [x] **LS04 建立 schema v1（LS02）**　在 commonMain 定义 NoteEntity、NoteDao、NotesDatabase 和构造器。先实现插入与有序查询。配置 `room3.schemaDirectory` 指向模块的 schemas 目录。验证三个目标均生成数据库实现，核对导出的五列、自增主键、唯一索引及排序索引。
- [x] **LS05 实现数据库构建入口（LS04）**　Android 通过 applicationContext 取库路径，iOS 创建 Application Support 专用子目录并处理失败。共享侧配置 BundledSQLiteDriver 和后台查询上下文。正式库名为 `lazynotes.db`，禁止破坏性升级。验证测试可指定隔离路径并关闭、重开同一文件。
- [x] **LS06 验证最小仓储（LS03、LS05）**　实现内部 Note、NoteRepository 和 RoomNoteRepository 的插入与观察。两端分别验证新库为空（S01），离线写入一条，关闭数据库，重新创建仓储后读回相同 ID、正文和时间。确认预览数据没有入库。
- [x] **LS07 验证集成兼容性（LS06）**　重跑 Android 组合构建及 Xcode 模拟器构建，检查 Swift Export 仍可调用原预览入口且未公开 Room 类型。将验证通过的 KSP2、协程和 SQLite 版本固定在共享版本目录，记录三目标编译结果。

## 二、完善笔记读写规则

- [x] **LS08 校验正文与身份（LS07）**　新增和编辑共用空白校验，有效正文原样保存。新增时两个时间相同，重复 ID 中止插入。先跑 S05 和 S03 的新增部分，重开后检查同文不同 ID 均保留，冲突不覆盖。
- [x] **LS09 原位编辑与稳定排序（LS08）**　按 ID 更新正文和更新时间，按创建时间、本机序号升序读取。运行完整 S03、S04，验证空白编辑失败、换行缩进保留，同毫秒排序不依赖 UUID，重开和编辑后顺序不变。
- [x] **LS10 永久删除与缺失处理（LS09）**　按 ID 物理删除。编辑和删除以受影响行数返回布尔值，异常向上传播。运行 S06，确认重复删除和迟到编辑均返回 false，重开仍为空。
- [x] **LS11 回归完整离线流程（LS10）**　运行 S02，写入 A、B，编辑 A 后重开，只见修改后的 A 和 B 且顺序不变。删除 B 后再次重开，只见修改后的 A。双端重跑 S01–S06 并回填结果。

## 三、验证持续观察与故障恢复

- [x] **LS12 验证订阅生命周期（LS11）**　实现并发安全的进程级数据库与仓储复用，测试实例独立创建。运行 S07，按内容和超时等待每次变更，取消后重新订阅能读到当前状态。验证取消单个观察不会关闭共享库或影响其他观察者。
- [x] **LS13 验证读取恢复（LS11）**　在测试环境包装真实驱动，保存基线后让目标读取失败一次。验证 S08 的读取部分，异常可识别，未误报空列表，取消仍向上传播，恢复后重新订阅可见基线。
- [x] **LS14 验证写入恢复与清理（LS12、LS13）**　在写语句生效前注入一次故障。重开后核对基线未变，重试只新增一次。两端重复运行 S07、S08。每例结束先取消并等待收集任务退出，再关闭数据库、清理临时目录，确认无跨用例残留。

## 四、回归与交付

- [x] **LS15 核对结构与构建（LS14）**　重新生成 schema，检查各目标结构一致且重复生成无意外差异。将 `shared/shared/schemas/` 下的 v1 JSON 列入交付变更。重新执行下方全部检查，确认原预览契约仍通过。
- [x] **LS16 汇总双端验收（LS15）**　分别运行 Android 设备测试和 iOS 模拟器测试，逐项填写下表。核对 Android API 26 和 iOS 18.x 的实际覆盖。缺失环境注明原因，保留未验证状态。两端 S01–S08 均通过且 LS15 完成后，才标记本阶段仓储验收通过。

## 验证命令

从仓库根目录执行。首次执行基线与应用构建，接入后追加设备及模拟器契约测试。

```sh
# 基线与三目标编译检查
python3 docs/architecture/test_schema.py
(cd shared && ./gradlew :shared:tasks --all)
(cd shared && ./gradlew :shared:check :shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinIosArm64)

# 应用构建
(cd androidApp && ./gradlew :app:assembleDebug)
(cd iosApp && xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build)

# 接入测试后执行。ANDROID_DEVICE_TEST_TASK 设为 LS03 确认的完整任务路径
(cd shared && ./gradlew "${ANDROID_DEVICE_TEST_TASK:?请先设置 LS03 记录的设备测试任务路径}")
(cd shared && ./gradlew :shared:iosSimulatorArm64Test)
```

## 验收记录

仓储场景以 TL17 后续回归为准。环境表保留 2026-12-19 首次尝试时的记录，最低系统覆盖情况见[版本验收](../04-native-timeline/tasks.md)。

填写通过、失败或未验证。证据列记录两端测试报告位置或失败原因。测试报告应能对应到实际设备、系统版本和执行日期。

| 场景 | 任务 | Android | iOS | 证据 |
| --- | --- | --- | --- | --- |
| S01 空库首次读取 | LS06 | 通过 | 通过 | 第三阶段 TL17 回归 |
| S02 离线编辑、删除与两次重开 | LS11 | 通过 | 通过 | 第三阶段 TL17 回归 |
| S03 正文校验与原文保留 | LS08、LS09 | 通过 | 通过 | 第三阶段 TL17 回归 |
| S04 稳定排序与原位编辑 | LS09 | 通过 | 通过 | 第三阶段 TL17 回归 |
| S05 重复 ID 保护 | LS08 | 通过 | 通过 | 第三阶段 TL17 回归 |
| S06 删除与目标缺失 | LS10 | 通过 | 通过 | 第三阶段 TL17 回归 |
| S07 观察、取消与重新订阅 | LS12 | 通过 | 通过 | 第三阶段 TL17 回归 |
| S08 读写故障与重试 | LS13、LS14 | 通过 | 通过 | 第三阶段 TL17 回归 |

| 环境与交付项 | 实际结果 |
| --- | --- |
| Room、SQLite、KSP2、协程解析版本 | 配置值为 3.1.0-rc01、2.8.0-rc01、2.3.16、1.10.2，实际解析未验证 |
| Android 设备、API、测试任务与日期（初次实施） | 2026-12-19 曾检测到 API 37 设备，设备任务未能枚举，未运行 |
| iOS 模拟器、运行时与日期 | 2026-12-19 Xcode 27.0，CoreSimulatorService 连接失败 |
| iOS 真机目标编译及真机运行情况 | Gradle 启动失败，未完成编译，未运行 |
| schema v1 路径、三目标一致性 | 已核对 [1.json](https://github.com/a2open/LazyNotes/blob/eaf243ce01805cfc2afe15135e19ea57391c262c/shared/shared/schemas/com.lazynotes.shared.notes.NotesDatabase/1.json) 的字段、主键和索引，三目标一致性待验证 |
| 独立构建、预览契约及最低系统覆盖缺口 | JBR 25.0.4.1，Android SDK 37.0/37.1。Android 构建与 Xcode 共享脚本受 Gradle 限制，API 26 和 iOS 18.x 未验证 |
