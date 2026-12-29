# 鸿蒙共享层

在 Android Studio 新窗口打开 `ohosShared/`。在 Project 视图展开外部模块分组下的 `shared → src`，可编辑 `commonMain`、`ohosMain` 和对应的测试。工程根目录下的 `shared/` 存放构建脚本和输出，源码在仓库的 [shared/shared/src](../shared/shared/src) 中。

[工程设置](settings.gradle.kts) 将模块目录固定到真实源码位置，并指定[鸿蒙模块脚本](shared/build.gradle.kts)。这样两个工程共用业务源码与 Room 基线，各自加载独立的编译器和[版本目录](gradle/libs.versions.toml)。Android 和 iOS 使用 [shared](../shared/README.md)，请分窗口打开，避免重复索引。

日常构建由 Hvigor 自动同步。手动验证时按[鸿蒙工程说明](../harmonyApp/README.md)设置 `DEVECO_SDK_HOME`，在本目录运行：

```sh
./gradlew :shared:syncOhosDebug
```

输出位于 `shared/build/ohos/`。同步任务先核对双架构数据库结构和 ArkTS 声明，再复制动态库和声明到鸿蒙应用。
