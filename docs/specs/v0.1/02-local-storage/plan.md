# LazyNotes v0.1 · 第二阶段 · 本地存储实施计划

**状态**　待实施。依据 [功能规格](spec.md)、[v0.1 架构设计](../../../architecture/v0.1.md) 和 [Room KMP 决策](../../../adr/0004-room-kmp.md)。

**交付目标**　在 Android 和 iOS 上通过同一套仓储契约测试，证明游客笔记可离线保存、按原顺序读回、原位编辑和永久删除。随实现提交 Room schema v1。两个首页继续使用第一阶段的预览入口。

## 1. 构建与依赖

保留三个独立构建入口。共享库使用现有 Kotlin 2.5.0、AGP 9.5.3、Gradle 9.7.1，Gradle 运行环境使用 JDK 25，Android JVM 编译目标为 17。最低支持 Android API 26 和 iOS 18.0。保留 Swift 6、Swift Export 与模块名 LazyNotesShared。

| 组件 | 计划配置 | 验证依据 |
| --- | --- | --- |
| Room Gradle 插件 | `androidx.room3` 固定为 `3.1.0-rc01` | 使用 `room3` 扩展配置 schema 输出 |
| Room 运行库 | `androidx.room3:room3-runtime` | 与插件共用同一个版本键，放入 commonMain |
| Room 编译器 | `androidx.room3:room3-compiler` | 同版本，分别加入 `kspAndroid`、`kspIosArm64`、`kspIosSimulatorArm64` |
| SQLite | `androidx.sqlite:sqlite-bundled` 候选 `2.8.0-rc01` | 对齐 Room 3.1 发布记录中的 SQLite 依赖，检查三端解析结果 |
| KSP2 与协程 | `com.google.devtools.ksp`、`kotlinx-coroutines-core`、`kotlinx-coroutines-test` | 首次构建验证兼容性后写入确切版本，协程运行库与测试库同版 |

在 `shared/gradle/libs.versions.toml` 集中声明版本和别名，在 `shared/build.gradle.kts` 声明插件，在 `shared/shared/build.gradle.kts` 应用插件并接入依赖、测试与 schema 输出。应用工程只消费共享库。统一使用 `androidx.room3` 包，不引入 Room 2.x、旧版 SQLite 兼容包装器或动态版本。

**先验证再扩展**　用下文的真实 notes 表、最小插入和观察查询跑通三目标代码生成。两平台各写一条、关闭并重开同一文件，再验证 Android 组合构建和 Xcode 链接。若候选依赖冲突，记录失败目标、解析版本及错误，优先调整配套依赖，保留指定的 Room 版本。

## 2. 共享数据层

以下路径相对于 `shared/shared/`。业务代码统一放在各源集的 `kotlin/com/lazynotes/shared/notes/` 包下。

| 位置 | 主要类型 | 职责 |
| --- | --- | --- |
| commonMain | Note、NoteRepository | 定义时间线读取、写入和缺失语义 |
| commonMain | NoteEntity、NoteDao、NotesDatabase、NotesDatabaseConstructor | 定义表、索引、查询及数据库构造契约 |
| commonMain | RoomNoteRepository、共享建库函数 | 校验正文、转换模型、配置驱动与后台执行上下文 |
| androidMain | Android 数据库构建入口 | 使用 applicationContext 和 getDatabasePath 获取绝对路径 |
| iosMain | iOS 数据库构建入口 | 创建 Application Support 下的应用专用子目录，检查错误并传入绝对路径 |
| commonTest | NoteRepositoryContract | 编写 S01–S08 共用场景，接收可关闭和重开的测试环境 |
| Android 设备测试、iosTest | 平台测试入口 | 创建独立临时目录、调用共享场景、清理文件 |

### 数据库与身份

1. 正式库名为 `lazynotes.db`，数据库版本为 1。通过 `@ConstructedBy` 指向共享的 expect 构造器，由 Room 为各平台生成 actual 实现。使用 BundledSQLiteDriver 和后台查询协程上下文。
2. 按 [设计 SQL](../../../architecture/schema-v1.sql) 声明五个非空字段。自增主键 `local_seq` 只存在于实体中。`id` 建唯一索引，`created_at_ms` 和 `local_seq` 依次组成升序索引。保留设计中的索引名。
3. 调用方提供 UUID 和 UTC 毫秒时间。新增时令更新时间等于创建时间。仓储向上只返回 ID、正文、创建时间和更新时间，不暴露本机序号。
4. 生产入口按应用进程复用一个数据库和仓储，首次初始化需保证并发安全。通过构造函数注入 DAO。测试使用独立实例，可替换文件路径，避免触及正式库。取消页面订阅不关闭进程级数据库。
5. 将 schema 导出到 `schemas/`。核对生成的 `1.json` 中的表、列、主键及两个索引，确认各目标结构一致后纳入 Git。禁止破坏性回退。后续升版保留 v1 基线，增加旧库迁移测试。

### 仓储行为

| 入口 | 实现方式 | 成功与失败 |
| --- | --- | --- |
| `observeTimeline()` | DAO 返回 Flow，按创建时间、本机序号升序查询全部记录，逐条映射为 Note | 空库发出空列表。读取错误向上传播，重新订阅重新查询 |
| `insert(note)` | 检查正文非空白，保留原文，执行冲突中止的插入 | 提交后返回。重复 ID 抛出错误，禁止替换或忽略 |
| `edit(id, body, updatedAtMs)` | 校验正文，按 ID 单条更新正文和更新时间 | 影响一行返回 true，零行返回 false，不补插 |
| `delete(id)` | 按 ID 单条物理删除 | 影响一行返回 true，零行返回 false，不生成副本 |

写操作使用挂起函数。空白输入在访问 DAO 前拒绝。保留存储异常和协程取消语义，禁止把异常转换成空列表或 false。每个写操作独立提交，避免将前一次成功写入卷入后一次失败。列表只由查询流更新，不手工拼接。仓储、Room 类型和 Flow 保持在共享库内部，后续由 TimelineStore 消费。

## 3. 实施顺序与通过条件

| 顺序 | 实施内容 | 继续下一步的条件 |
| --- | --- | --- |
| 1 | 配置依赖、测试入口、数据库和最小读写路径 | 三目标生成代码，双端可重开读回，两个应用仍能构建 |
| 2 | 完成仓储写入校验、稳定排序、原位编辑和物理删除 | 双端 S01–S06 通过，核对 schema v1 |
| 3 | 验证持续观察、故障恢复与资源释放 | 双端 S07、S08 通过，重复运行无残留数据 |
| 4 | 回归独立构建，整理测试证据 | 保留预览契约，记录平台、系统、任务、实际版本和未覆盖项 |

## 4. 双端验收设计

沿用 [规格中的 S01–S08](spec.md)，统一从 NoteRepository 观察结果。平台只提供文件、数据库生命周期和故障条件，不单独维护 DAO 测试。Android 现有配置只有 host test，实施时增加设备测试与 runner。iOS 使用 Kotlin/Native 模拟器测试运行共享契约，另行验证真机目标编译和 Xcode 集成。

| 场景 | 测试安排 | 断言重点 |
| --- | --- | --- |
| S01、S02 | 新文件离线启动，插入 A、B，修改 A，重开，删除 B，再重开 | 空库无样例，重开后先见修改后的 A 和 B，最终仅剩修改后的 A |
| S03、S05 | 固定 UUID，覆盖空白、多行缩进、同文不同 ID 和重复 ID | 有效文本逐字保留，失败前后完整快照一致 |
| S04、S06 | 让 UUID 字典序与同毫秒插入顺序相反，补写更早记录，再验证迟到的编辑与重复删除 | 顺序稳定，编辑仅改正文和更新时间，缺失返回 false |
| S07 | 同一收集协程逐步等待初始、插入、编辑和删除结果，再取消重订阅 | 按内容等待并设置超时，允许重复通知，不依赖固定延时或回调次序 |
| S08 | 先写入基线并关闭，测试环境用可控的驱动包装器分别对读取和写入注入一次错误，恢复后重开原文件并重试 | 读取明确失败，写入失败无部分变更，原记录完整，重试只新增一次 |

故障注入只放在测试环境，正常操作委托给真实 bundled 驱动。写故障在目标写语句生效前触发，避免模拟提交成功后丢失应答。S08 验证仓储可见结果，不宣称覆盖多语句事务回滚。现有 SQL 回滚测试保留。每例结束先取消收集并等待退出，再关闭数据库并清理整个临时目录。

## 5. 验证与交付

从仓库根目录执行以下检查。先用任务列表确认新增 Android 设备测试任务的实际名称，再在连接的 API 26 设备或模拟器上运行该任务。仅执行 check 不代表设备测试通过。

```sh
python3 docs/architecture/test_schema.py
(cd shared && ./gradlew :shared:tasks --all)
(cd shared && ./gradlew :shared:check :shared:iosSimulatorArm64Test :shared:compileKotlinIosArm64)
(cd androidApp && ./gradlew :app:assembleDebug)
(cd iosApp && xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build)
```

核对 iOS 测试实际使用的运行时，优先覆盖 iOS 18.x。Xcode 构建应沿用原脚本触发 Swift Export。检查生成的 LazyNotesShared 模块和静态库，确认预览接口可用且没有公开数据库类型。真机目标编译、模拟器测试与真机运行分别记录。

交付时附上两个平台各自的 S01–S08 结果、最低系统覆盖情况、依赖解析结果与 schema v1。无法运行的项目标为未验证并写明原因。第三阶段再接入输入、确认、失败重试与时间分组，第四阶段替换原生首页。此阶段无需 Bmob 凭据。

## 参考资料

- [Room 3 发布记录](https://developer.android.com/jetpack/androidx/releases/room3)
- [Room KMP 官方配置](https://developer.android.com/kotlin/multiplatform/room)
- [AndroidX SQLite 发布记录](https://developer.android.com/jetpack/androidx/releases/sqlite)
