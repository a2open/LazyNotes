# Android 客户端

独立 Gradle 构建，版本 `0.2.0`（`versionCode = 2`），最低 API 26。使用 Android Studio 打开 `androidApp/`，Android Gradle 使用 Android Studio 自带的 JBR 25，Java 编译目标为 17。需安装 Android SDK Platform 37.1（应用）和 37.0（共享库），可通过 `ANDROID_HOME` 共享同一套 SDK。

## 架构与模块

- [MainActivity](app/src/main/kotlin/com/lazynotes/android/MainActivity.kt) 仅启用边到边显示并挂载 `LazyNotesTheme { LazyNotesApp() }`，不持有业务 `ViewModel`。
- [AppNavigation](app/src/main/kotlin/com/lazynotes/android/navigation/AppNavigation.kt) 基于 **AndroidX Navigation 3（1.2.2）** 组装返回栈与 `NavDisplay`：`AppNavigator` 仅封装 `navigate`、`popBack`、`popToRoot` 通用栈原语，各 Feature（`timeline`、`chatinfo`、`tags`、`search`）自行维护路由键与 `entryProvider` 扩展。
- 每个页面通过 `ViewModelStoreNavEntryDecorator` 按导航条目作用域获取专属 `AndroidViewModel`（出栈自动调用 `onCleared()` 关闭 KMP Store）；检索结果点击通过 `LocalResultEventBus` 回传 `LocateNoteResult` 给首页定位并高亮。
- [settings.gradle.kts](settings.gradle.kts) 通过 Composite Build 把 `com.lazynotes:shared` 解析到 `../shared` 工程内的 `:shared` 模块，无需私有 Maven 仓库。

## 构建与检查

在 `androidApp/` 目录运行：

```sh
./gradlew :app:dependencyInsight --configuration debugRuntimeClasspath --dependency com.lazynotes:shared
./gradlew :app:assembleDebug
```

输出包位于 `app/build/outputs/apk/debug/app-debug.apk`。在线环境可另执行 `./gradlew :app:lintDebug` 与 Android Compose Preview 渲染检查。
