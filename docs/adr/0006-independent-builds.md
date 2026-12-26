# 原生应用独立构建，KMP 统一版本管理

**已采纳 · v0.1，v0.3 修订**　[调整计划和实测](../architecture/v0.3-toolchain.md)

模拟两个原生团队已有各自工程和发版节奏的场景。一个 Git 仓库方便检出、跨端评审和展示，两个 Gradle 构建与一个 Xcode 工程分别拥有入口。根目录不放 settings.gradle.kts 或 Wrapper，子目录没有独立 Git 历史。

## v0.3 至 v0.4 的目标依赖方向

```mermaid
flowchart TD
    A[androidApp / Android 应用] -->|Maven 或源码| S[shared / KMP 构建]
    I[iosApp / Xcode 工程] -->|SKIE framework| S
    H[harmonyApp / ArkUI] -.->|v0.4 动态库与类型声明| S
    V[统一版本目录] --> A
    V --> S
    S --> M[共享库模块 :shared]
    M --> C[commonMain]
    M --> D[androidMain]
    M --> E[iosMain]
    M -.-> O[ohosMain]
```

- Android 和 shared 保留各自的 Wrapper，在各自的 `settings.gradle.kts` 导入同一份版本目录。组合构建由发起方选择 Gradle 运行版本，两套 Wrapper 都要验证。独立消费 Maven 时随 SDK 提供同版本的目录快照，客户端无需检出共享源码。
- Xcode 从 shared 构建 `LazyNotesShared` framework，只在生成 Apple 框架时启用 SKIE。SwiftPM 继续管理 Nuke 等原生包。共享工程不依赖应用私有配置。
- 鸿蒙通过同一个 `:shared` 的 OHOS 目标使用 `commonMain`。CPF 与官方 Kotlin 的版本差异在同一目录显式登记。在 SKIE 支持 CPF 前，按构建选择编译器，鸿蒙构建只启用 OHOS 目标及对应插件。

## 演进和取舍

集中管理让 Kotlin 编译器和序列化插件一起升级，Android 与共享库能核对同一组候选依赖，出问题时也能按同一版本回退。每次变更仍要核查实际解析图、各端生成接口及旧库兼容性。原生 SDK、签名及系统最低版本由各端工程管理。

| 阶段 | 工程目标 |
|---|---|
| v0.1 | Android 依赖替换与 Xcode 源码联调。两个客户端均能读出共享快照 |
| v0.2 | 建立共享库版本号、公共 API 基线、变更记录 |
| v0.3 | 统一版本管理，完成双端 SDK 与插件调整。Android 复验 Maven 和源码切换，iOS 从 Swift Export 切换为 SKIE 并支持 16.0，复核 SwiftPM 分发 |
| v0.4 | [鸿蒙接入验证](../architecture/v0.4.md)。在 shared 增加 OHOS 目标与 AKInterop，复验 Android 两种消费模式及 iOS SKIE |
| v0.5 | 鸿蒙原生应用对齐 v0.3，验证三个客户端的共享接口、平台适配与同步 |
| v0.5 后另排 | GitHub Actions 自动验证、构建与发布，共享变更触发三个客户端回归 |
| v1.0 | 通过不同客户端分别锁定不同 SDK 版本验证独立升级和回退，单独验证 Room 数据迁移兼容性 |
