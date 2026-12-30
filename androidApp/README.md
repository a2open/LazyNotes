# Android 客户端

> [应用版本目录](gradle/libs.versions.toml)管理 Android 插件、Compose、导航、图片加载与测试依赖。最低 API 26 及应用 compileSdk 37.1 保持不变。

独立 Gradle 构建，版本 `0.3.0`（`versionCode = 3`），最低 API 26。使用 Android Studio 打开 `androidApp/`，Android Gradle 使用 Android Studio 自带的 JBR 25，Java 编译目标为 17。需安装 Android SDK Platform 37.1（应用）和 37.0（共享库），可通过 `ANDROID_HOME` 共享同一套 SDK。

## 架构与模块

- [MainActivity](app/src/main/kotlin/com/lazynotes/android/MainActivity.kt) 仅启用边到边显示并挂载 `LazyNotesTheme { LazyNotesApp() }`，不持有业务 `ViewModel`。
- [AppNavigation](app/src/main/kotlin/com/lazynotes/android/navigation/AppNavigation.kt) 基于 **AndroidX Navigation 3（1.2.2）** 组装返回栈与 `NavDisplay`：`AppNavigator` 仅封装 `navigate`、`popBack`、`popToRoot` 通用栈原语，各 Feature（`timeline`、`profile`、`settings`、`auth`、`tags`、`search`）自行维护路由键与 `entryProvider` 扩展。
- 每个页面通过 `ViewModelStoreNavEntryDecorator` 按导航条目作用域获取专属 `AndroidViewModel`（出栈自动调用 `onCleared()` 关闭 KMP Store）；检索结果点击通过 `LocalResultEventBus` 回传 `SelectedNoteResult` 给首页定位并高亮。
- [Gradle 设置](settings.gradle.kts) 通过 `includeBuild("../shared")` 引入共享源码。Gradle 按组名和模块名将 `com.lazynotes:shared` 解析为本地项目。

## 代码格式

Android Studio 使用项目的 [.editorconfig](../.editorconfig) 格式化 Kotlin、Compose 和 Gradle Kotlin 脚本。以 [Android Kotlin 风格指南](https://developer.android.com/kotlin/style-guide) 为基准，使用 4 空格缩进、100 字符行宽和显式导入。多行声明和调用沿用项目的尾逗号习惯。

在编辑器中执行 Reformat Code（macOS 默认 `⌘⌥L`）。长字符串和部分条件表达式可能不会自动折行，提交前检查可读性。

## 构建与检查

保留相邻的 `shared/` 目录，在 `androidApp/` 执行：

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

共享层依赖 `org.cpf.kotlin:akinterop-annotation`。仓库已配置，无需安装鸿蒙 SDK。

输出包位于 `app/build/outputs/apk/debug/app-debug.apk`。在线环境可另执行 `./gradlew :app:lintDebug` 与 Android Compose Preview 渲染检查。

## 内存泄漏检测

仅 Debug 构建接入 Studio LeakCanary。在 `androidApp/` 下连接一台 API 29 及以上的设备，执行以下命令构建、安装并启动监测。报告保存在本地构建目录。

```sh
mkdir -p build/leaks
android profiler leakcanary start --project=. --module=:app --output=build/leaks/
```

反复进入搜索、聊天信息和标签管理页面，每次返回首页。等待几秒后运行 `android profiler leakcanary stop`，查看泄漏报告。堆快照可能包含笔记内容，请勿提交到仓库。

## 自动化测试

在 `androidApp/` 运行以下任务，Windows 使用 `.\gradlew.bat`。

| 任务 | 验证范围 |
| --- | --- |
| `./gradlew :app:testDebugUnitTest` | JVM 上的导航栈操作、点击节流和时间格式化 |
| `./gradlew :app:connectedUiTestAndroidTest` | 已连接设备或模拟器上的 Compose 交互、状态恢复、列表定位、逐层返回及搜索结果回传 |

组件测试用虚构状态和回调验证 Android 交互。定位测试通过真实 Store 写入虚构笔记，专用 `uiTest` 构建使用独立包名 `com.lazynotes.android.uitest`，与日常安装的数据隔离。设备任务结束后核对实际执行数和失败数，安装失败时构建成功也可能没有执行用例。

[输入反馈](../shared/shared/src/commonTest/kotlin/com/lazynotes/shared/timeline/ComposerFeedbackTest.kt)、业务规则、Store 状态转换和数据库契约在 [共享层](../shared/shared/README.md) 维护。在 `shared/` 运行 `./gradlew :shared:testAndroidHostTest`，涉及存储或平台入口的改动另运行 `./gradlew :shared:connectedAndroidDeviceTest`。
