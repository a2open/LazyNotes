# Android 客户端

独立 Gradle 构建，最低 API 24。Android Studio 打开 androidApp/。Android Gradle 使用 Android Studio 自带的 JBR 25，Java 编译目标为 17。安装 Android SDK Platform 37.1（应用）和 37.0（共享库），首次同步需要访问 Google Maven、Maven Central、Gradle 插件与发行仓库。两套构建可通过 ANDROID_HOME 定位同一个 SDK。

[MainActivity](app/src/main/kotlin/com/lazynotes/android/MainActivity.kt) 调用 `TimelinePreview.snapshot()`，由 Compose 展示共享标题、样例 ID 和正文。[settings.gradle.kts](settings.gradle.kts) 通过 Composite Build 把 com.lazynotes:shared 解析到 ../shared 工程内的 :shared 模块，本阶段无需私有 Maven 仓库。

在 androidApp/ 运行：

```sh
./gradlew :app:dependencyInsight --configuration debugRuntimeClasspath --dependency com.lazynotes:shared
./gradlew :app:assembleDebug
```

先检查依赖指向本地构建，再检查 app/build/outputs/apk/debug/app-debug.apk。第一阶段启动后显示虚构笔记，其内容和 ID 应与 iOS 一致。该数据不写入数据库。
