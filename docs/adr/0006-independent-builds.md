# 单仓库内分别维护 Android、iOS 与 KMP 构建

**已采纳 · v0.1**

模拟两个原生团队已有各自工程和发版节奏的场景。一个 Git 仓库方便检出、跨端评审和展示，两个 Gradle 构建与一个 Xcode 工程分别拥有入口。根目录不放 settings.gradle.kts 或 Wrapper，子目录没有独立 Git 历史。

## 依赖方向

```mermaid
flowchart TD
    A[androidApp / Android 应用] -->|Composite Build| S[shared / KMP 构建]
    I[iosApp / Xcode 工程] -->|Run Script| S
    S --> M[共享库模块 :shared]
    M --> C[commonMain]
    M --> D[androidMain]
    M --> E[iosMain]
```

- Android 和 KMP 分别维护 Wrapper、插件和版本目录。组合构建时由发起构建的一方选择 Gradle 运行版本，两套 Wrapper 都要通过验证。共享工程不能反向引用应用或读取应用私有配置。
- iOS 只构建自身所需的 Swift Export 模块，无需先打 Android 包。共享工程的 Gradle 配置仍可能需要 Android SDK，首次搭建时验证。
- v0.1 的独立性指构建入口和职责边界。源码联调仍依赖同一份 shared 检出。独立选择 SDK 版本要等二进制发布链路完成。

## 演进和取舍

统一根 Gradle 工程的配置更少，但会改变已有 Android 团队的构建入口。三个仓库可以独立授权和管理历史，但会增加个人项目联调与版本协调成本。选定的布局需要维护两份构建配置，并验证两端对共享 API 的兼容性。

| 阶段 | 工程目标 |
|---|---|
| v0.1 | Android 依赖替换与 Xcode 源码联调。两个客户端均能读出共享快照 |
| v0.2 | 建立共享库版本号、公共 API 基线、变更记录 |
| v0.3 | Android 使用 Maven，iOS 评估 Swift Export 生成 Swift 包并通过 SPM 分发。允许显式切回源码，同一构建只能选择一种模式 |
| v0.4 | GitHub Actions 自动验证、构建与发布，共享变更触发两个客户端回归 |
| v1.0 | 通过不同客户端分别锁定不同 SDK 版本验证独立升级和回退，单独验证 Room 数据迁移兼容性 |
