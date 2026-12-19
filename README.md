# LazyNotes · 懒人笔记

像给自己发消息一样记录灵感。首版聚焦离线文字笔记，后续加入标签、组合检索、跨设备同步和图片。

[产品需求](docs/PRD.md) · [交互原型](docs/LazyNotes.html) · [版本计划](docs/roadmap.md) · [技术设计](docs/architecture/v0.1.md)

## 工程布局

一个仓库承载三个独立工程，模拟 Android 与 iOS 团队从各自的原生工程逐步引入 KMP。根目录负责文档与协作，各工程保留自己的构建入口。

| 工程 | 职责 | 开发入口 |
|---|---|---|
| [androidApp](androidApp/README.md) | Kotlin、Compose，最低 API 26 | Android Studio 打开 androidApp/ |
| [iosApp](iosApp/README.md) | Swift、SwiftUI，最低 iOS 18.0 | Xcode 打开 iosApp/LazyNotes.xcodeproj |
| [shared](shared/README.md) | KMP 业务状态、Room、平台桥接 | Android Studio 打开 shared/ |

## v0.1 · 第一阶段

两个客户端直接调用同一份 [KMP 快照](shared/shared/src/commonMain/kotlin/com/lazynotes/shared/TimelinePreview.kt)。验收时两端均应显示「懒人笔记」、demo-001 和同一条骑行笔记。此阶段没有录入、存储或网络功能。正式游客首页将以空时间线启动。

使用 Android Studio 自带的 JBR 25 运行 Android Gradle，准备 Android SDK Platform 37.1（应用）和 37.0（共享库）、完整 Xcode，分别进入上述工程目录按对应 README 构建。根目录没有 Gradle Wrapper。工程配置采用 Gradle 9.7.1、AGP 9.5.3 和 Kotlin 2.5.0，完整版本组合待标准构建验证。

iOS 使用 Kotlin 2.5 Swift Export 直接集成。Android 应用与共享库最低 API 26。迁移前的 Framework 链接结果不覆盖当前 Swift Export 构建，详见 [iOS 联调说明](iosApp/README.md)。

## 产品与数据库设计

可直接下载并用浏览器打开交互原型。使用 Python 3 在根目录运行以下命令，验证本地存储设计。

```sh
python3 docs/architecture/test_schema.py
```

[工程边界与依赖演进](docs/adr/0006-independent-builds.md) · [领域术语](CONTEXT.md)
