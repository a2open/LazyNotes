# 原生应用独立构建，按工程管理依赖

**已采纳 · v0.1，v0.4 修订**　[调整计划和实测](../architecture/v0.3-toolchain.md)

模拟两个原生团队已有各自工程和发版节奏的场景。一个 Git 仓库方便检出、跨端评审和展示，三个 Gradle 构建与一个 Xcode 工程分别拥有入口。根目录不放 settings.gradle.kts 或 Wrapper，子目录没有独立 Git 历史。

## 工程依赖方向

```mermaid
flowchart TD
    A[androidApp / Android 应用] -->|源码| S[shared / KMP 构建]
    I[iosApp / Xcode 工程] -->|SKIE framework| S
    H[harmonyApp / ArkUI] -->|动态库与类型声明| P[ohosShared / CPF 构建]
    L[应用依赖] --> A
    K[标准 KMP 依赖] --> S
    P --> C
    S --> M[共享库模块 :shared]
    M --> C[commonMain]
    M --> D[androidMain]
    M --> E[iosMain]
    P --> O[ohosMain]
```

- Android 和 shared 保留各自的 Wrapper。Android 固定通过组合构建引用相邻的共享源码，见 [Android 构建说明](../../androidApp/README.md)。
- Xcode 从 shared 构建 `LazyNotesShared` framework，只在生成 Apple 框架时启用 SKIE。SwiftPM 继续管理 Nuke 等原生包。共享工程不依赖应用私有配置。
- 鸿蒙通过独立的 ohosShared 工程复用 `commonMain`。在解析插件前选择编译器，鸿蒙构建只启用 OHOS 目标及对应插件。

## 版本目录边界

各工程按工具链管理依赖。Android 和共享库一起检出，不再发布本地 Maven 制品或交付版本快照。

| 目录 | 加载范围 | 管理内容 |
| --- | --- | --- |
| [Android 应用](../../androidApp/gradle/libs.versions.toml) | Android 的 `libs` | 应用插件、UI、导航、图片和测试依赖 |
| [标准 KMP](../../shared/gradle/libs.versions.toml) | 默认 shared 的 `libs` | Android 与 iOS 目标、KSP、Room、SKIE、网络与测试依赖 |
| [OHOS](../../ohosShared/gradle/libs.versions.toml) | ohosShared 的 `libs` | CPF、AKInterop、上游 Room 处理器 |

三个 Gradle 工程分别自动加载各自的 `gradle/libs.versions.toml`。

## 演进和取舍

Android 和标准 KMP 分别锁定 Kotlin、AGP 和序列化版本。升级时在各自目录内对齐编译器插件，并检查组合构建的依赖解析结果。升级 Room 时分别核对两套运行库、处理器和各端 schema。原生 SDK、签名及系统最低版本由各端工程管理。

| 阶段 | 工程目标 |
|---|---|
| v0.1 | Android 依赖替换与 Xcode 源码联调。两个客户端均能读出共享快照 |
| v0.2 | 建立共享库版本号、公共 API 基线、变更记录 |
| v0.3 | 统一版本管理，完成双端 SDK 与插件调整。Android 复验 Maven 和源码切换，iOS 从 Swift Export 切换为 SKIE 并支持 16.0，复核 SwiftPM 分发 |
| v0.4 | [鸿蒙接入验证](../architecture/v0.4.md)。按构建拆分版本目录，在 shared 增加 OHOS 目标与 AKInterop，复验 Android 两种消费模式及 iOS SKIE |
| v0.5 | 鸿蒙原生应用对齐 v0.3，验证三个客户端的共享接口、平台适配与同步 |
| v0.5 后另排 | GitHub Actions 自动验证、构建与发布，共享变更触发三个客户端回归 |
| v1.0 | 通过不同客户端分别锁定不同 SDK 版本验证独立升级和回退，单独验证 Room 数据迁移兼容性 |
