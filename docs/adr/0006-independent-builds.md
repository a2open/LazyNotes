# 原生应用独立构建，按工程管理依赖

**已采纳 · v0.1，v0.4 修订**　[调整计划和实测](../architecture/v0.3-toolchain.md)

模拟两个原生团队已有各自工程和发版节奏的场景。一个 Git 仓库方便检出、跨端评审和展示，两个 Gradle 构建与一个 Xcode 工程分别拥有入口。根目录不放 settings.gradle.kts 或 Wrapper，子目录没有独立 Git 历史。

## v0.3 至 v0.4 的目标依赖方向

```mermaid
flowchart TD
    A[androidApp / Android 应用] -->|Maven 或源码| S[shared / KMP 构建]
    I[iosApp / Xcode 工程] -->|SKIE framework| S
    H[harmonyApp / ArkUI] -.->|v0.4 动态库与类型声明| S
    V[SDK 坐标与版本] --> A
    V -->|标准构建| S
    L[应用依赖] --> A
    K[标准 KMP 或 OHOS 依赖] -->|按构建模式选择| S
    S --> M[共享库模块 :shared]
    M --> C[commonMain]
    M --> D[androidMain]
    M --> E[iosMain]
    M -.-> O[ohosMain]
```

- Android 和 shared 保留各自的 Wrapper。组合构建由发起方选择 Gradle 运行版本，两套 Wrapper 都要验证。Android 源码联调和 Maven 消费都引用 `sdk.shared`，切换方式见 [Android 构建说明](../../androidApp/README.md#构建与检查)。
- Xcode 从 shared 构建 `LazyNotesShared` framework，只在生成 Apple 框架时启用 SKIE。SwiftPM 继续管理 Nuke 等原生包。共享工程不依赖应用私有配置。
- 鸿蒙通过同一个 `:shared` 的 OHOS 目标使用 `commonMain`。在解析插件前选择编译器，鸿蒙构建只启用 OHOS 目标及对应插件。

## v0.4 版本目录边界

v0.3 用一个目录协调工具链升级，发布时会把 Compose 等应用依赖也复制到 Maven 仓库。接入 CPF 后，标准 KMP 和鸿蒙需要选择不同的编译器。因此 v0.4 按构建划分依赖，只交付客户端需要的 SDK 坐标和版本。

| 目录 | 加载范围 | 管理内容 |
| --- | --- | --- |
| [Android 应用](../../androidApp/gradle/libs.versions.toml) | Android 的 `libs` | 应用插件、UI、导航、图片和测试依赖 |
| [标准 KMP](../../shared/gradle/kmp.versions.toml) | 默认 shared 的 `libs` | Android 与 iOS 目标、KSP、Room、SKIE、网络与测试依赖 |
| [OHOS](../../shared/gradle/ohos.versions.toml) | `-Pohos=true` 时 shared 的 `libs` | CPF、AKInterop、上游 Room 处理器 |
| [SDK 契约](../../gradle/sdk.versions.toml) | Android 与标准 shared 的 `sdk` | `sharedSdk` 版本和 `shared` 坐标，随 AAR 发布版本快照 |

Android 自动加载本地目录。shared 显式选择一个文件，避免 Gradle 自动导入标准目录。独立消费时通过 `-PversionCatalog` 指向随 SDK 交付的快照，应用自己的插件和依赖仍由本地目录决定。旧快照只作为客户端输入保留。

## 演进和取舍

Android 和标准 KMP 分别锁定 Kotlin、AGP 和序列化版本。升级时在各自目录内对齐编译器插件，并核对 Maven 与源码模式的实际解析结果。升级 Room 时分别核对两套运行库、处理器和各端 schema。原生 SDK、签名及系统最低版本由各端工程管理。

| 阶段 | 工程目标 |
|---|---|
| v0.1 | Android 依赖替换与 Xcode 源码联调。两个客户端均能读出共享快照 |
| v0.2 | 建立共享库版本号、公共 API 基线、变更记录 |
| v0.3 | 统一版本管理，完成双端 SDK 与插件调整。Android 复验 Maven 和源码切换，iOS 从 Swift Export 切换为 SKIE 并支持 16.0，复核 SwiftPM 分发 |
| v0.4 | [鸿蒙接入验证](../architecture/v0.4.md)。按构建拆分版本目录，在 shared 增加 OHOS 目标与 AKInterop，复验 Android 两种消费模式及 iOS SKIE |
| v0.5 | 鸿蒙原生应用对齐 v0.3，验证三个客户端的共享接口、平台适配与同步 |
| v0.5 后另排 | GitHub Actions 自动验证、构建与发布，共享变更触发三个客户端回归 |
| v1.0 | 通过不同客户端分别锁定不同 SDK 版本验证独立升级和回退，单独验证 Room 数据迁移兼容性 |
