# LazyNotes · 懒人笔记

面向个人用户的本地优先（Local-First）跨端笔记项目。三端客户端全部采用原生 UI，业务逻辑、状态机与数据持久化层通过 Kotlin Multiplatform（KMP）+ Room KMP 共享，可选接入腾讯云 CloudBase 实现邮箱账号体系与跨端增量同步。

[架构决策](docs/adr/) · [版本规划](docs/roadmap.md) · [共享层 API](shared/API.md) · [更新日志](CHANGELOG.md) · [参与贡献](CONTRIBUTING.md)

## 平台与版本现状

| 子工程 | 技术栈 | 当前状态 | 最低系统 / 工具链 | 开发入口 |
| --- | --- | --- | --- | --- |
| [androidApp](androidApp/README.md) | Kotlin、Jetpack Compose、Navigation 3 | `0.3.0`（核心功能完成） | Android 8.0（API 26），compileSdk 37.1 | Android Studio 打开 `androidApp/` |
| [iosApp](iosApp/README.md) | Swift 6、SwiftUI、NavigationStack | `0.3.0`（核心功能完成） | iOS 16.0+，Xcode 26+（SKIE 0.10.17） | Xcode 打开 `iosApp/LazyNotes.xcodeproj` |
| [harmonyApp](harmonyApp/README.md) | ArkTS（状态管理 V2）、ArkUI | `v0.5` 开发中，已完成 API 20、26 分项回归和三端云同步联调 | HarmonyOS 6.0.0（API 20），targetSdk 26.0.1 | DevEco Studio 打开 `harmonyApp/` |
| [shared](shared/README.md) | KMP、Room KMP（v1）、Ktor、Coroutines | `0.3.0` + 鸿蒙时间线、主页、标签、检索、账号与资料、游客合并及同步接口 | JDK 25、Gradle 9.7.0、Kotlin 2.4.21 | Android Studio 打开 `shared/` |
| [ohosShared](ohosShared/README.md) | CPF Kotlin 2.4.21-0.1.0、AKInterop 1.3.0 | 供 `harmonyApp` 同步动态库与声明 | DevEco SDK + JDK 25 | Android Studio 另开窗口打开 `ohosShared/` |
| [cloudfunctions](cloudfunctions/README.md) | Node.js 20（CloudBase 事件函数） | 已实现会话核验、同步推拉、资料与注销编排 | Node.js 20+、`tcb` CLI | 根目录运行测试或部署 |

> [!NOTE]
> `v0.4.0` 是包含 Android `0.3.0` 候选产物与鸿蒙本地读写验证的仓库发布标签，可在 [GitHub Releases](https://github.com/a2open/LazyNotes/releases) 查看。鸿蒙 `v0.5` 尚未发布，详见[发布前验收记录](docs/specs/v0.5/tasks.md#05-发布前验收)。按[版本规划](docs/roadmap.md)，v0.6 至 v0.9 依次支持图片、系统智能助手、分享保存与链接预览、自动标签建议。v1.0 公开演示后，v1.1 加入图片文字识别，v1.2 支持批量整理。

## 仓库结构与构建边界

仓库根目录**没有**统一的 Gradle Wrapper。Android、iOS、鸿蒙与共享层各自维护构建入口和依赖目录，详见 [ADR 0006 独立构建决策](docs/adr/0006-independent-builds.md) 与 [Gradle 工程结构与鸿蒙接入流程](docs/architecture/gradle-ohos.md)：

```text
LazyNotes/
├── androidApp/        # Android 原生应用，通过 includeBuild("../shared") 直连共享源码
├── iosApp/            # iOS 原生工程，由 Xcode Run Script 调用 shared 生成 LazyNotesShared.framework
├── harmonyApp/        # 鸿蒙原生工程，由 Hvigor 自动调用 ohosShared 同步 libkn.so 与声明
├── shared/            # 标准 KMP 工程（Android + iOS），真实源码位于 shared/shared/src/
├── ohosShared/        # 鸿蒙 KMP 工程入口（CPF + AKInterop），与 shared/ 共用同一份源码目录
├── cloudfunctions/    # CloudBase 云函数与本地单元测试
└── docs/              # PRD、架构设计、ADR、阶段规格与学习资料
```

## 三端核心能力（Android / iOS / 鸿蒙）

- **时间线与离线写入**　游客无需登录即可记录，笔记通过 Room 保存在本机。时间线按 5 分钟间隔和跨日分组，支持长按复制、原位编辑、删除和单条保存失败重试。
- **全局输入规则**　三端与云端按 Unicode 17 扩展字素簇计数，单条正文上限 1,000 字，去重后最多 9 个标签。编辑正文时保留字面 `#词`，拒绝含 `U+FEFF` 的异常标签或纯不可见正文。
- **标签与检索**　新建笔记时自动提取空格分隔的 `#标签`，忽略大小写去重。长按气泡可增删标签，在个人主页可查看标签统计、重命名或删除标签。支持离线按关键词（250 ms 防抖）、日期、多标签交集或「未分类」筛选。点击结果可定位并高亮原笔记。搜索结果按读取到的创建时间显示，切换时区时不主动刷新。
- **账号与资料**　配置 CloudBase 后可用邮箱验证码注册、密码登录，修改昵称和头像。三端通过 Android Keystore、iOS Keychain 和鸿蒙系统关键资产保存凭据。冷启动时先恢复本地会话，再在后台核验。账号注销时若清理中断，可从个人主页继续。
- **游客合并与账号隔离**　登录后可选择保留游客笔记，或确认后在一次事务中迁入当前账号。笔记、标签和待同步操作按 `space_id` 隔离。
- **文字与标签同步**　事务发件箱（Outbox）记录待上传操作，联网后增量同步。并发编辑以最后上传成功的版本为准，删除优先。云端拒绝某个标签时，无关笔记仍可上传，修正标签后自动重传。鸿蒙时间线用[红色箭头和感叹号](harmonyApp/README.md#失败标记与冲突处理)分别提示本地保存失败和云端同步失败，点击可重试。

## 本地运行与构建

克隆仓库时请保留各子工程的相对路径：

```sh
git clone https://github.com/a2open/LazyNotes.git
cd LazyNotes
```

### Android

需要 JDK 25、Android SDK Platform `37.1`（应用）和 `37.0`（共享库），配置 `ANDROID_HOME`。在 `androidApp/` 下运行或用 Android Studio 打开该目录：

```sh
cd androidApp
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

### iOS

需要完整 Xcode（Swift 6）、JDK 25 与 Android SDK（用于 Gradle 解析共享工程）。用 Xcode 打开 `iosApp/LazyNotes.xcodeproj`，选择 `LazyNotes` scheme 和 iOS 16+ arm64 模拟器运行；或执行：

```sh
cd iosApp
xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGN_ALLOWED=NO build
```

### 鸿蒙

最低支持 HarmonyOS 6.0.0（API 20），目标 SDK `26.0.1`。用 DevEco Studio 打开 `harmonyApp/`，安装依赖并配置签名后运行 `entry`。Hvigor 会自动调用 `ohosShared/` 同步 `libkn.so` 与 `ffi_export.d.ts`。详情与命令行构建见 [harmonyApp/README.md](harmonyApp/README.md)。

配置 CloudBase 后，从个人主页进入[注册与登录](harmonyApp/README.md#注册与登录)。注册时可跳过昵称和头像，登录后点击身份卡片即可在[个人信息](harmonyApp/README.md#个人信息)中补充或修改。

### CloudBase 开发环境（可选）

不配置 CloudBase 时，应用默认以本地游客模式运行，所有离线能力均可完整调试。如需联调登录、资料与跨端云同步：

1. 在 CloudBase 控制台创建开发环境并复制环境 ID。
2. 在控制台 **身份认证 → Token 管理** 核对单用户「最大会话数」。多端同时登录时，按需调大上限。本次联调使用的免费体验环境上限为 `1`，需错开登录。另一台设备登录后，原设备在续期或冷启动时可能提示重新登录，本地笔记仍可读。
3. 复制 [配置示例](.cloudbase/project.example.json) 为 `.cloudbase/project.json`（已被 Git 忽略，勿填写服务端密钥），将 `your-env-id` 替换为实际环境 ID 并核对 `site`（`domestic`）与 `region`。
4. 按 [cloudfunctions/README.md](cloudfunctions/README.md) 部署云函数并配置数据库集合权限与索引。
5. 修改 `.cloudbase/project.json` 后重新构建共享库（Gradle 会从中生成内部 `DEVELOPMENT_ENVIRONMENT` 常量）。

## 文档索引

- **开发与接口**：[领域术语](CONTEXT.md) · [共享层结构](shared/shared/README.md) · [共享层 API 手册](shared/API.md) · [共享层变更记录](shared/CHANGELOG.md) · [Gradle 与鸿蒙接入](docs/architecture/gradle-ohos.md)
- **需求与规划**　[产品需求文档 (PRD)](docs/PRD.md) · [产品决策](docs/product-decisions.md) · [版本规划](docs/roadmap.md) · [系统智能助手规格 (v0.7)](docs/specs/system-assistant.md) · [图片文字识别决策 (v1.1)](docs/adr/0007-image-ocr.md) · [批量整理规格 (v1.2)](docs/specs/note-selection-and-merge.md) · [交互原型 (HTML)](docs/LazyNotes.html)
- **架构与存储**：[ADR 决策记录](docs/adr/) · [v0.3 架构](docs/architecture/v0.3.md) · [v0.3 工具链迁移](docs/architecture/v0.3-toolchain.md) · [v0.4 鸿蒙评估](docs/architecture/v0.4.md) · [v1 SQL 验证](docs/architecture/schema-v1.sql)（根目录运行 `python3 docs/architecture/test_schema.py`）
- **界面参考**：[时间线](docs/screenshots/timeline.jpg) · [搜索](docs/screenshots/search.jpg) · [个人主页](docs/screenshots/profile.jpg) · [设置](docs/screenshots/settings.jpg)
