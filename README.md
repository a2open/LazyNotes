# LazyNotes · 懒人笔记

**像给自己发消息一样记笔记。** 打开就能写，用 `#标签` 整理，断网也能按关键词、日期和标签找回笔记。

[版本发布](https://github.com/a2open/LazyNotes/releases) · [快速开始](#快速开始) · [更新日志](CHANGELOG.md) · [反馈问题](https://github.com/a2open/LazyNotes/issues/new/choose) · [参与贡献](CONTRIBUTING.md) · [Apache-2.0](LICENSE)

| 记录灵感 | 组合搜索 | 管理标签 |
| :---: | :---: | :---: |
| ![时间线中的文字笔记和标签](docs/screenshots/timeline.jpg) | ![按关键词、日期和标签筛选笔记](docs/screenshots/search.jpg) | ![查看关联笔记数、重命名或删除标签](docs/screenshots/tags.jpg) |

试着发送 `周六去看展 #周末 #清单`，再点气泡下方的标签，或在搜索中同时选中两个标签，点结果回到原笔记。

**v0.3.0 候选版尚未发布。** 配置 CloudBase 后可注册登录并同步文字和标签。游客笔记仅存本机。当前表结构从 Room v1 重新起算。旧开发库 v2–v5 会清空重建。若曾安装最早的同版本 v1 开发包，需先备份并清除旧应用数据，避免同版本表结构冲突。

## 快速开始

**Android 安装包**（Android 8.0 及以上）可在 [GitHub Releases](https://github.com/a2open/LazyNotes/releases) 的版本附件中查找。如暂无 APK，可按下方步骤从源码运行。

只想预览交互？下载 [HTML 原型](docs/LazyNotes.html) 后用浏览器打开。原型也展示了规划中的图片和云同步功能，实际进度见[版本计划](docs/roadmap.md)。

从源码运行时请保留三个子工程的相对路径。先克隆整个仓库，再任选一个平台。

```sh
git clone https://github.com/a2open/LazyNotes.git
cd LazyNotes
```

### Android

安装 JDK 25 和 Android SDK Platform 37.1、37.0，设置 `ANDROID_HOME`。用 Android Studio 打开 `androidApp/`，选择 API 26 或更高版本的设备运行。也可以在仓库根目录执行以下命令生成调试包。

```sh
cd androidApp
./gradlew -PuseSharedSource=true :app:assembleDebug
```

Windows PowerShell 下将最后一行换成 `.\gradlew.bat -PuseSharedSource=true :app:assembleDebug`。生成的 APK 位于 `androidApp/app/build/outputs/apk/debug/app-debug.apk`（相对仓库根目录）。

### iOS

在 Mac 上准备完整 Xcode、JDK 25 和 Android SDK。用 Xcode 打开 `iosApp/LazyNotes.xcodeproj`，选择 `LazyNotes` scheme 和 iOS 18 或更高版本的 arm64 模拟器运行。Xcode 会自动构建共享模块。真机签名和命令行构建见 [iOS 说明](iosApp/README.md)。

### CloudBase 开发环境（可选）

运行当前版本的本地笔记功能无需配置 CloudBase。使用 CloudBase MCP 开发云端功能时，每位开发者都需要绑定自己的开发环境。

1. 在 CloudBase 控制台创建或选择自己的开发环境，复制完整的环境 ID（不要填写环境名称）。
2. 在控制台 **身份认证 → Token 管理** 中将单用户「最大会话数」从默认值 `1` 调大（如 `5` 或 `10`），以支持 Android 与 iOS 同账号同时在线；默认值 `1` 会在第二台设备登录时自动吊销旧设备的刷新令牌（修改仅对新登录会话生效；注：免费体验版套餐受限锁定为 `1`，双端联调需错开登录或升级套餐）。
3. 在仓库根目录将 [配置示例](.cloudbase/project.example.json) 复制为 `.cloudbase/project.json`。已有本地配置时跳过复制。
4. 编辑 `.cloudbase/project.json`，将 `your-env-id` 替换为自己的环境 ID，并核对站点 `site` 和地域 `region`。示例使用国内站（`domestic`）和上海地域（`ap-shanghai`）。

Git 会忽略本地的 `.cloudbase/project.json`。请保留示例文件中的占位符，不要在这两个文件中填写服务端密钥。

双端调试构建会从该文件提取国内站环境 ID，修改后需重新构建。请先部署[会话检查函数](cloudfunctions/README.md)并配置冻结集合权限。没有配置或没有本地凭据时，应用仍以游客身份运行。配置环境后从个人主页进入登录注册。切换环境时必须重新构建共享库。

## 项目文档

[产品需求](docs/PRD.md) · [交互原型](docs/LazyNotes.html) · [版本计划](docs/roadmap.md) · [v0.2 技术架构](docs/architecture/v0.2.md) · [v0.1 技术架构](docs/architecture/v0.1.md)

## 工程布局

一个仓库承载三个独立工程，模拟 Android 与 iOS 团队从各自的原生工程逐步引入 KMP。根目录负责文档与协作，各工程保留自己的构建入口。

| 工程 | 职责 | 版本与平台 | 开发入口 |
| --- | --- | --- | --- |
| [androidApp](androidApp/README.md) | Kotlin、Compose、Navigation 3 | `0.3.0`（API 26+） | Android Studio 打开 `androidApp/` |
| [iosApp](iosApp/README.md) | Swift 6、SwiftUI、NavigationStack | `0.3.0`（iOS 18.0+） | Xcode 打开 `iosApp/LazyNotes.xcodeproj` |
| [shared](shared/README.md) | KMP 共享状态、标签解析、Room KMP（v1） | `0.3.0`（API 26+ / iOS 18.0+） | Android Studio 打开 `shared/` |

## 当前开发 · v0.3.0（账号与同步）

已完成 [v0.1 本地文字](docs/specs/v0.1/04-native-timeline/tasks.md) 与 [v0.2 整理与检索](docs/specs/v0.2/04-native-ui/tasks.md) 的双端功能开发与验收：

- **本地时间线**：游客空态启动、跟随系统深浅色、反向列表布局、多行输入与回车换行、5 分钟/跨日时间分组、长按复制正文、原位编辑与直接删除、发送失败重试。
- **标签整理**：发送时自动提取空白分隔的 `#标签`（忽略大小写去重，保留 `C#` 等字面文本，纯标签不可发送）；正文下方展示可点击标签；长按气泡可打开标签编辑面板增删或新建标签；移除最后一个关联后自动归入未分类并清理零关联标签。
- **聊天信息与标签管理**：从个人主页进入标签管理。标签管理页展示关联笔记数，支持重名冲突校验与带影响数量确认的安全删除（保留所有笔记正文）。
- **离线组合检索与定位**：支持关键词、本地日期（全部/今天/近 7 天/近 30 天/自定义起止日）、多标签交集与未分类（与具体标签互斥）实时离线筛选；点击结果直接返回首页定位原气泡并短暂高亮，普通返回保留首页输入与列表位置。

后续版本按 [版本规划](docs/roadmap.md) 推进：v0.4 图片与图文、[v0.5 批量整理](docs/specs/note-selection-and-merge.md)、v1.0 公开演示。

## 环境与构建

根目录没有 Gradle Wrapper，请分别进入三个子工程按对应 README 构建：

- **工具链**：Android Studio 自带 JBR 25（Java 编译目标 17）、Gradle 9.7.1、AGP 9.5.3、Kotlin 2.5.0、Android SDK Platform 37.1（应用）与 37.0（共享库）、完整 Xcode（Swift 6）。
- **跨端集成**：Android 默认使用[固定版本 Maven 依赖](androidApp/README.md)，源码联调传入 `-PuseSharedSource=true`；iOS 通过 Kotlin 2.5 Swift Export 直接导出 `LazyNotesShared` 模块，由 Xcode 构建脚本自动触发。详见 [shared/API.md](shared/API.md) 与 [shared/CHANGELOG.md](shared/CHANGELOG.md)。

## 原型与存储设计

使用 Python 3 在根目录运行以下命令可验证 [v1 SQL 设计](docs/architecture/schema-v1.sql)。当前 Room v1 的验证方式见[共享层说明](shared/README.md)。

```sh
python3 docs/architecture/test_schema.py
```

[工程边界与依赖演进](docs/adr/0006-independent-builds.md) · [领域术语](CONTEXT.md)
