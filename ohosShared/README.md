# 鸿蒙共享层（ohosShared）

供鸿蒙工程使用的独立 Gradle 入口（CPF Kotlin 2.4.21-0.1.0 + AKInterop 1.3.0）。它与标准 KMP 工程 [shared](../shared/README.md) 共用同一份源码目录 [shared/shared/src/](../shared/shared/README.md)，通过独立的 [settings.gradle.kts](settings.gradle.kts) 与 [gradle/libs.versions.toml](gradle/libs.versions.toml) 隔离插件与依赖解析。

> [!TIP]
> 如需在 Android Studio 中同时查看 `shared/` 与 `ohosShared/`，请分窗口打开，避免同一源码目录被重复索引。

## 构建与同步

日常开发无需手动运行本目录的 Gradle 命令——直接构建或运行 `harmonyApp/` 时，Hvigor 会自动触发 `:entry:syncOhosDebug` 完成双架构编译、Room v1 结构与类型声明校验，并将产物同步至鸿蒙工程。

如需单独排查鸿蒙共享库编译或链接问题，请设置 `DEVECO_SDK_HOME` 后在本目录运行：

```sh
# macOS / Linux（Windows PowerShell 使用 .\gradlew.bat）
./gradlew :shared:syncOhosDebug
```

产物输出在 `shared/build/ohos/`（相对 `ohosShared/`），详见 [Gradle 工程结构与鸿蒙接入流程](../docs/architecture/gradle-ohos.md)。
