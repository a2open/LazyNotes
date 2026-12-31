# Android 客户端

独立 Gradle 构建，版本 `0.3.0`（`versionCode = 3`），最低 API 26，targetSdk 37，compileSdk 37.1（共享层 compileSdk 37.0）。依赖由 [libs.versions.toml](gradle/libs.versions.toml) 独立管理，需 JDK 25（Java 编译目标 17）。

## 架构与模块

- [MainActivity](app/src/main/kotlin/com/lazynotes/android/MainActivity.kt)：启用边到边显示并挂载 `LazyNotesTheme { LazyNotesApp() }`，不持有业务 `ViewModel`。
- [AppNavigation](app/src/main/kotlin/com/lazynotes/android/navigation/AppNavigation.kt)：基于 **AndroidX Navigation 3（1.2.2）** 组装返回栈与 `NavDisplay`；`AppNavigator` 封装 `navigate`、`popBack`、`popToRoot` 栈原语，各 Feature（`timeline`、`profile`、`settings`、`auth`、`tags`、`search`）各自维护路由键与 `entryProvider` 扩展。
- **状态与回调**：页面通过 `ViewModelStoreNavEntryDecorator` 按导航条目作用域持有专属 `AndroidViewModel`（出栈自动调用 `onCleared()` 关闭 KMP Store）；检索结果定位通过 `LocalResultEventBus` 回传 `SelectedNoteResult`。
- **共享层联调**：[settings.gradle.kts](settings.gradle.kts) 通过 `includeBuild("../shared")` 直接将 `com.lazynotes:shared` 解析为本地共享源码。

## 代码格式

Android Studio 共用根目录 [.editorconfig](../.editorconfig)（4 空格缩进、100 字符行宽、显式导入、尾逗号，基准为 [Android Kotlin 风格指南](https://developer.android.com/kotlin/style-guide)）。

## 构建与检查

保留相邻的 `shared/` 目录，在 `androidApp/` 执行（Windows PowerShell 使用 `.\gradlew.bat`）：

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

输出 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。共享层依赖 `org.cpf.kotlin:akinterop-annotation`（仓库已配置，无需安装鸿蒙 SDK）。联网环境可按需追加 `./gradlew :app:lintDebug`。

## 内存泄漏检测

Debug 构建接入了 Studio LeakCanary。连接 API 29+ 设备后在 `androidApp/` 下运行：

```sh
mkdir -p build/leaks
android profiler leakcanary start --project=. --module=:app --output=build/leaks/
```

往返进入搜索、个人主页、标签管理与设置页并返回首页后，执行 `android profiler leakcanary stop` 查看报告（堆快照可能含测试笔记，勿提交至仓库）。

## 自动化测试

| 任务（在 `androidApp/` 下执行） | 验证范围 |
| --- | --- |
| `./gradlew :app:testDebugUnitTest` | JVM 导航栈操作、点击节流与时间格式化 |
| `./gradlew :app:connectedUiTestAndroidTest` | 设备/模拟器 Compose 交互、状态恢复、列表定位、逐层返回及搜索结果回传 |

专用 `uiTest` 构建使用独立包名 `com.lazynotes.android.uitest` 与日常安装隔离；设备任务结束后请核对实际执行与失败数。共享层规则、Store 状态机与 Room 契约测试在 `shared/` 下执行（见 [shared/README.md](../shared/README.md)）。
