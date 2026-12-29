# LazyNotes · 懒人笔记

**像给自己发消息一样记笔记。** 打开就能写，用 `#标签` 整理，断网也能按关键词、日期和标签找回笔记；配置 CloudBase 后可以同步云端文字和标签。

[版本发布](https://github.com/a2open/LazyNotes/releases) · [快速开始](#快速开始) · [更新日志](CHANGELOG.md) · [反馈问题](https://github.com/a2open/LazyNotes/issues/new/choose) · [参与贡献](CONTRIBUTING.md) · [Apache-2.0](LICENSE)

| 记录灵感 | 组合搜索 | 个人主页 | 设置 |
| :---: | :---: | :---: | :---: |
| ![时间线中的文字笔记和标签](docs/screenshots/timeline.jpg) | ![按关键词、日期和标签筛选笔记](docs/screenshots/search.jpg) | ![个人主页的笔记统计、同步与标签管理](docs/screenshots/profile.jpg) | ![账号安全与应用设置](docs/screenshots/settings.jpg) |

试着发送 `周六去看展 #周末 #清单`，再点气泡下方的标签，或在搜索中同时选中两个标签，点结果回到原笔记。

**v0.3.0 无需注册即可离线使用，游客笔记保存在本机；** 配置 CloudBase 后可注册登录并跨端同步文字和标签。本版本将本地数据库重新定版为 Room v1 初始基线（含多空间隔离与同步元数据）。

## 快速开始

**Android 8.0 及以上**可在 [v0.4.0 Release](https://github.com/a2open/LazyNotes/releases/tag/v0.4.0) 下载 Android 安装包。v0.4.0 是仓库发布标签，配套 APK 的应用内版本为 0.3.0。如需自行构建或接入自己的 CloudBase 环境，请按下方步骤从源码运行。

只想预览交互？下载 [HTML 原型](docs/LazyNotes.html) 后用浏览器打开。原型也展示了规划中的图片与批量整理功能，实际进度见[版本计划](docs/roadmap.md)。

从源码运行时请保留各子工程的相对路径。先克隆整个仓库，再任选一个平台。

```sh
git clone https://github.com/a2open/LazyNotes.git
cd LazyNotes
```

### Android

安装 JDK 25 和 Android SDK Platform 37.1、37.0，设置 `ANDROID_HOME`。用 Android Studio 打开 `androidApp/`，选择 API 26 或更高版本的设备运行。也可以在仓库根目录执行以下命令通过共享源码生成调试包（独立 Maven 消费方式见[共享层说明](shared/README.md)）：

```sh
cd androidApp
./gradlew -PuseSharedSource=true :app:assembleDebug
```

Windows PowerShell 下将最后一行换成 `.\gradlew.bat -PuseSharedSource=true :app:assembleDebug`。生成的 APK 位于 `androidApp/app/build/outputs/apk/debug/app-debug.apk`（相对仓库根目录）。

### iOS

在 Mac 上准备完整 Xcode、JDK 25 和 Android SDK。用 Xcode 打开 `iosApp/LazyNotes.xcodeproj`，选择 `LazyNotes` scheme 和 iOS 16 或更高版本的 arm64 模拟器运行。Xcode 会自动构建共享模块。真机签名、命令行构建与本地 SwiftPM 实验包见 [iOS 说明](iosApp/README.md)。

### 鸿蒙（v0.5 开发中）

v0.5 最低安装版本为 HarmonyOS 6.0.0（API 20），目标 SDK 为 26.0.1。用 DevEco Studio 打开 `harmonyApp/`，安装依赖并配置签名后运行 `entry`。构建 Debug HAP 时，Hvigor 自动调用[ohosShared](ohosShared/README.md) 的 Gradle Wrapper 同步共享库。SDK 路径、签名和测试见[鸿蒙工程说明](harmonyApp/README.md)。[游客时间线](docs/specs/v0.5/tasks.md)支持本地发送、复制、编辑和删除，暂未接入账号与同步。

### CloudBase 开发环境（可选）

本地游客模式无需配置 CloudBase。如需体验或联调登录注册、个人资料与跨端云同步，每位开发者都需要绑定自己的 CloudBase 开发环境。

1. 在 CloudBase 控制台创建或选择自己的开发环境，复制完整的环境 ID（不要填写环境名称）。
2. 在控制台 **身份认证 → Token 管理** 中将单用户「最大会话数」从默认值 `1` 调大（如 `5` 或 `10`），以支持 Android 与 iOS 同账号同时在线；默认值 `1` 会在第二台设备登录时自动吊销旧设备的刷新令牌（修改仅对新登录会话生效；注：免费体验版套餐受限锁定为 `1`，双端联调需错开登录或升级套餐）。
3. 在仓库根目录将 [配置示例](.cloudbase/project.example.json) 复制为 `.cloudbase/project.json`。已有本地配置时跳过复制。
4. 编辑 `.cloudbase/project.json`，将 `your-env-id` 替换为自己的环境 ID，并核对站点 `site` 和地域 `region`。示例使用国内站（`domestic`）和上海地域（`ap-shanghai`）。

Git 会忽略本地的 `.cloudbase/project.json`。请保留示例文件中的占位符，不要在这两个文件中填写服务端密钥。

双端调试构建会从该文件提取国内站环境 ID，修改后需重新构建共享库。请先按[云函数说明](cloudfunctions/README.md)部署账号核验、增量同步、个人资料与账号注销相关云函数，并配置受限集合权限与索引。没有配置或没有本地凭据时，应用仍以游客身份运行；配置环境后可从首页气泡头像或顶栏「更多」进入个人主页登录注册。

## 项目文档

[产品需求](docs/PRD.md) · [交互原型](docs/LazyNotes.html) · [版本计划](docs/roadmap.md) · [v0.3 技术架构](docs/architecture/v0.3.md) · [v0.2 技术架构](docs/architecture/v0.2.md) · [v0.1 技术架构](docs/architecture/v0.1.md)

## 工程布局

Android、iOS 和鸿蒙客户端各自构建，复用同一个 KMP 共享工程。参见[Gradle 工程结构与鸿蒙接入流程](docs/architecture/gradle-ohos.md)，了解三端如何构建和调用共享库。云端配套函数位于 [cloudfunctions/](cloudfunctions/README.md)。

| 工程 | 职责 | 版本与平台 | 开发入口 |
| --- | --- | --- | --- |
| [androidApp](androidApp/README.md) | Kotlin、Compose、Navigation 3 | `0.3.0`（API 26+） | Android Studio 打开 `androidApp/` |
| [iosApp](iosApp/README.md) | Swift 6、SwiftUI、NavigationStack | `0.3.0`（iOS 16.0+） | Xcode 打开 `iosApp/LazyNotes.xcodeproj` |
| [harmonyApp](harmonyApp/README.md) | ArkTS、ArkUI、游客时间线 | `0.4.0`（鸿蒙模拟器验收通过） | DevEco Studio 打开 `harmonyApp/` |
| [shared](shared/README.md) | KMP 共享状态、认证与同步、标签解析、Room KMP（v1） | `0.3.0`（API 26+ / iOS 16.0+） | Android Studio 打开 `shared/` |

## 当前候选版 · v0.3.0（账号、跨端同步与输入限制）

已完成 [v0.1 本地文字](docs/specs/v0.1/04-native-timeline/tasks.md)、[v0.2 整理与检索](docs/specs/v0.2/04-native-ui/tasks.md) 与 [v0.3 账号与同步](docs/architecture/v0.3.md) 的双端核心能力开发：

- **本地时间线**：游客空态启动、跟随系统深浅色、反向列表布局、多行输入与回车换行、5 分钟/跨日时间分组、长按复制正文、原位编辑与直接删除、发送失败重试。
- **全局输入限制**：双端共享 Unicode 17 扩展字素簇计数，游客与已登录账号共用同一套规则；单条正文最多 1,000 字、去重后最多 9 个标签，超限时标红提示超出数量并阻止提交，同时保留输入内容。
- **标签整理与管理**：发送时自动提取空白分隔的 `#标签`（忽略大小写去重，保留 `C#` 等字面文本，纯标签不可发送）；正文下方展示可点击标签；长按气泡可打开标签编辑面板增删或新建标签；经个人主页进入标签管理，支持查看关联笔记数、重名校验与安全删除（保留笔记正文）。
- **离线组合检索与定位**：支持关键词（防抖实时匹配）、本地日期（全部/今天/近 7 天/近 30 天/自定义起止日）、多标签交集与未分类（与具体标签互斥）离线筛选；点击结果直接返回首页定位原气泡并短暂高亮，普通返回保留首页输入与列表位置。
- **账号体系与个人主页**：配置 CloudBase 后支持邮箱验证码注册、邮箱密码登录、本地安全存储（Android Keystore / iOS Keychain）与冷启动自动会话恢复；点击首页气泡头像或顶栏「更多」进入个人主页，统一承载资料卡与统计、查看聊天记录、标签管理、个人信息（云端昵称与私有头像本地缓存）、设置、修改密码、退出登录（保留云端与本机未同步数据）及账号注销（邮箱二次验证、云端冻结与断点续跑清理）。
- **游客合并与跨端同步**：登录后若存在游客笔记，展示目标账号与数量确认，同意后按单事务迁入并按比较键复用同名标签（拒绝则保留在本机）；底层采用单库多空间（Room v1）与持久化操作队列，支持离线写入、增量分页拉取、并发冲突收敛（编辑按云端成功顺序覆盖、删除优先）、同步失败气泡红叹号提示与个人主页手动重试。

**v0.3 发布前计划**　Android 与共享层共用 [SDK 坐标和版本](gradle/sdk.versions.toml)。iOS 已切换到 SKIE，已按[工具链计划](docs/architecture/v0.3-toolchain.md)将最低版本降到 16.0。下方构建说明对应当前可运行的候选工程，迁移进度见[验收清单](docs/specs/v0.3/05-release/tasks.md)。

[v0.4 全部验收通过](docs/specs/v0.4/tasks.md)，包括鸿蒙游客笔记本地持久化、异常恢复和 iOS 16 兼容性复验。

按[版本规划](docs/roadmap.md)，v0.5 正在鸿蒙端对齐 v0.3 功能。图片与图文顺延至 v0.6，[批量整理](docs/specs/note-selection-and-merge.md)顺延至 v0.7，v1.0 公开演示。

## 环境与构建

根目录没有 Gradle Wrapper，各子工程的 README 列出了对应的构建步骤。

- **工具链**：Android Studio 自带 JBR 25（Java 编译目标 17）、Gradle 9.7.0、AGP 9.3.1、Kotlin 2.4.21、Android SDK Platform 37.1（应用）与 37.0（共享库）、完整 Xcode（Swift 6）。
- **依赖管理**　[Android 应用](androidApp/gradle/libs.versions.toml)、[标准 KMP](shared/gradle/libs.versions.toml) 和 [OHOS](ohosShared/gradle/libs.versions.toml) 各自管理依赖及插件。Android SDK 发布时仅附带 SDK 坐标和版本快照。
- **跨端集成**：Android 默认使用共享源码，独立消费[本地 Maven 制品](androidApp/README.md)时传入 `-PuseSharedSource=false`。iOS 通过 SKIE 0.10.17 生成 `LazyNotesShared` 模块（由 Xcode 构建脚本自动触发），并附带[本地 SwiftPM 实验包](iosApp/README.md#本地-swiftpm-实验)。详见 [shared/API.md](shared/API.md) 与 [shared/CHANGELOG.md](shared/CHANGELOG.md)。

## 原型与存储设计

使用 Python 3 在根目录运行以下命令可验证 [v1 SQL 设计](docs/architecture/schema-v1.sql)。当前 Room v1 的验证方式见[共享层说明](shared/README.md)。

```sh
python3 docs/architecture/test_schema.py
```

[工程边界与依赖演进](docs/adr/0006-independent-builds.md) · [领域术语](CONTEXT.md)
