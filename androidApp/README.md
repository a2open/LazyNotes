# Android 客户端

> [应用版本目录](gradle/libs.versions.toml)管理 Android 插件、Compose、导航、图片加载与测试依赖。最低 API 26 及应用 compileSdk 37.1 保持不变。

独立 Gradle 构建，版本 `0.3.0`（`versionCode = 3`），最低 API 26。使用 Android Studio 打开 `androidApp/`，Android Gradle 使用 Android Studio 自带的 JBR 25，Java 编译目标为 17。需安装 Android SDK Platform 37.1（应用）和 37.0（共享库），可通过 `ANDROID_HOME` 共享同一套 SDK。

## 架构与模块

- [MainActivity](app/src/main/kotlin/com/lazynotes/android/MainActivity.kt) 仅启用边到边显示并挂载 `LazyNotesTheme { LazyNotesApp() }`，不持有业务 `ViewModel`。
- [AppNavigation](app/src/main/kotlin/com/lazynotes/android/navigation/AppNavigation.kt) 基于 **AndroidX Navigation 3（1.2.2）** 组装返回栈与 `NavDisplay`：`AppNavigator` 仅封装 `navigate`、`popBack`、`popToRoot` 通用栈原语，各 Feature（`timeline`、`profile`、`settings`、`auth`、`tags`、`search`）自行维护路由键与 `entryProvider` 扩展。
- 每个页面通过 `ViewModelStoreNavEntryDecorator` 按导航条目作用域获取专属 `AndroidViewModel`（出栈自动调用 `onCleared()` 关闭 KMP Store）；检索结果点击通过 `LocalResultEventBus` 回传 `SelectedNoteResult` 给首页定位并高亮。
- [settings.gradle.kts](settings.gradle.kts) 默认使用共享源码替换 `com.lazynotes:shared`。应用通过 `sdk.shared` 引用[共享库坐标与版本](../gradle/sdk.versions.toml)。`-PversionCatalog` 只替换 `sdk`，应用自己的 `libs` 始终从本工程读取。

## 构建与检查

**日常修改 KMP** 时，在 `androidApp/` 可显式选择源码联调，省去每轮本地发布。Android Studio 可以在用户级 `gradle.properties` 配置同名属性。独立消费时显式关闭源码联调。

```sh
./gradlew -PuseSharedSource=true :app:assembleDebug :app:testDebugUnitTest
```

共享 SDK 会传递 `org.cpf.kotlin:akinterop-annotation`。应用的 [仓库配置](settings.gradle.kts) 已包含 CPF 仓库，无需安装鸿蒙 SDK。

**候选版或公共 API、依赖、导出、打包配置变更** 时，按[共享库说明](../shared/README.md)从同一份源码生成本地仓库（默认 `../shared/build/repository`）。将应用单独检出到没有共享源码的目录，在该副本中运行下列命令，将仓库路径换成实际绝对路径，目录快照路径中的 `0.3.0` 对应要锁定的 SDK 版本。升级或回退时显式选择另一版本的快照。随后回到原工程，将三个属性替换为 `-PuseSharedSource=true` 重跑，核对依赖分别只使用 Maven 的 Android 变体或 `project :shared:shared`。

```sh
./gradlew -PuseSharedSource=false -PsharedRepo=/绝对路径 -PversionCatalog=/绝对路径/catalog/0.3.0/sdk.versions.toml :app:dependencyInsight --configuration debugRuntimeClasspath --dependency com.lazynotes:shared
./gradlew -PuseSharedSource=false -PsharedRepo=/绝对路径 -PversionCatalog=/绝对路径/catalog/0.3.0/sdk.versions.toml :app:assembleDebug :app:testDebugUnitTest
```

**兼容旧快照**　使用拆分前的仓库时，将 `-PversionCatalog` 指向原有的 `catalog/0.3.0/lazynotes.versions.toml`。旧目录中的应用插件和 UI 依赖不会覆盖当前工程的配置。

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
