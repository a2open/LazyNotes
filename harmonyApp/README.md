# LazyNotes 鸿蒙验证工程

v0.4 用一个 ArkUI 页面验证 ArkTS 调用 KMP、游客笔记离线写入和进程重启后重读。应用包名为 `com.lazynotes.ohos`，没有网络权限。只使用虚构数据。设备验收进度见[任务清单](../docs/specs/v0.4/tasks.md)。

## 构建

[Gradle 工程结构与鸿蒙接入流程](../docs/architecture/gradle-ohos.md)用三张图说明共享库如何编译、文件同步到哪里，以及 ArkTS 如何调用 Kotlin。

**日常开发**　保留 `harmonyApp/` 与 `shared/` 的相邻目录结构。用 DevEco Studio 打开 `harmonyApp/`，完成依赖安装和签名配置，选择 Debug 运行 `entry`。首次构建或修改 Kotlin 后，直接重新构建即可。无需预先执行 Gradle，也不要把 `ohos=true` 写进 `gradle.properties`。

[entry 构建脚本](entry/hvigorfile.ts)让 ArkTS 编译和动态库处理共同等待 `:entry:syncOhosDebug`。[同步脚本](hvigor/syncOhosDebug.ts)调用 Gradle Wrapper，自动传入 `-Pohos=true` 和当前 SDK 路径。若 `JAVA_HOME` 缺失或指向无效目录，脚本会尝试为 Gradle 子进程选用 SDK 旁的 `jbr/`。每次 Debug 打包都由 Gradle 检查变更，未变化的编译、链接任务可显示 `UP-TO-DATE`。同步失败会中止构建，请先检查日志中的 Gradle 错误。

**命令行构建**　以下示例在 Windows、DevEco Studio 26.0.1 及其自带的 JBR 25 上验证。工程声明兼容 API 17，最低运行版本待实测。在仓库根目录打开 PowerShell，将 `$studio` 换成实际安装目录。命令行启动 Hvigor 时要提供 `DEVECO_SDK_HOME`。

```powershell
$studio = 'D:\devecostudio\DevEco Studio'
$env:JAVA_HOME = "$studio\jbr"
$env:DEVECO_SDK_HOME = "$studio\sdk"
$env:PATH = "$studio\tools\node;$studio\tools\ohpm\bin;$studio\tools\hvigor\bin;$studio\sdk\default\openharmony\toolchains;$env:PATH"

Set-Location harmonyApp
ohpm.bat install
if ($LASTEXITCODE -ne 0) { throw '鸿蒙依赖安装失败' }
hvigorw.bat --mode module -p product=default -p module=entry@default -p buildMode=debug assembleHap
```

- `syncOhosDebug` 会链接 Arm64 和 x64，分别核对 Room 六表 v1 及 ArkTS 声明，再向 `entry/libs` 写入各自的 `libkn.so` 和 SDK 的 `libc++_shared.so`。生成的声明放在 `entry/src/main/cpp/types/libkn`。
- 默认生成 `entry/build/default/outputs/default/entry-default-unsigned.hap`。调试时用 DevEco Studio 打开本目录，在 Signing Configs 中配置本地签名，选择匹配架构的设备运行 `entry`。签名文件及个人路径仅保留在本机。
- 如需单独排查共享库，保留上述环境变量，在 `shared/` 运行 `.\gradlew.bat -Pohos=true :shared:syncOhosDebug`。普通 Android / iOS 构建省略 `-Pohos=true`。鸿蒙模式单独解析 CPF 和 AKInterop，不加载 SKIE，也不发布 Android 制品。

## 测试

在本目录用 DevEco Studio 自带的 Node.js 24 运行 `node --test tests/*.test.mjs`。构建测试使用临时 Wrapper 验证参数、环境变量和失败处理。页面模型测试覆盖重复提交、重试、草稿保留、快照异常和退出页面。打开 `GuestNotesScreen.ets` 可预览浅色列表和深色读取失败状态，预览不打开数据库。

在 `shared/` 下使用 JDK 25 构建独立的 Room 测试程序。

```powershell
.\gradlew.bat -Pohos=true :shared:linkDebugTestOhosArm64 :shared:linkDebugTestOhosX64
```

测试程序位于 `shared/build/ohos/bin/ohosArm64/debugTest/test.kexe` 和 `shared/build/ohos/bin/ohosX64/debugTest/test.kexe`（相对 `shared/`）。在允许执行测试程序的鸿蒙调试设备上，使用匹配架构的程序与 `libc++_shared.so`，将 `TMPDIR` 指向可写临时目录。每个用例独立建库并清理。实际应用的签名安装、冷启动与故障恢复仍按 [H01、H02](../docs/PRD.md#06v04--鸿蒙本地读写技术验证) 验收。
