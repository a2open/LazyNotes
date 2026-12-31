# 参与 LazyNotes

欢迎提交 Issue、改进文档、补充测试或贡献代码。开始前建议先按 [README](README.md) 在本地跑通目标平台，再查阅对应子工程的 `AGENTS.md` 与 `README.md`。

## 反馈问题

提交前请先检索 [已有 Issue](https://github.com/a2open/LazyNotes/issues)。反馈问题时请附上：

- 平台、设备型号与系统版本、应用版本或提交号
- 复现步骤与预期/实际结果（构建失败请附执行目录、完整命令和首条报错）
- 请使用虚构数据（如 `买牛奶 #购物`）复现；公开截图和日志前请移除真实笔记、邮箱、凭据，勿上传本地数据库或签名文件

## 开发与提交流程

1. 从 `main` 拉取分支；涉及跨端业务规则、数据结构或导航变化时，先对照 [版本规划](docs/roadmap.md) 与 [领域术语](CONTEXT.md) 讨论。
2. 阅读根目录 [AGENTS.md](AGENTS.md) 及所涉及子工程规则：共享业务与存储位于 [shared](shared/AGENTS.md)，原生界面分别位于 [androidApp](androidApp/AGENTS.md)、[iosApp](iosApp/AGENTS.md) 和 [harmonyApp](harmonyApp/AGENTS.md)。
3. 单个 PR 聚焦单一主题；修改行为需同步更新单元测试/契约测试、原生 Preview 与文档（涉及共享接口时同步更新 [shared/API.md](shared/API.md)）。

## 改动验证清单

按受影响范围在对应目录执行检查（Windows PowerShell 将 `./gradlew` 替换为 `.\gradlew.bat`）：

| 改动范围 | 工作目录 | 验证命令 / 方式 |
| --- | --- | --- |
| Android | `androidApp/` | `./gradlew :app:assembleDebug :app:testDebugUnitTest`（按需运行 `:app:lintDebug`） |
| iOS | `iosApp/` | Xcode 运行或执行 [iosApp/README.md](iosApp/README.md) 中的 `xcodebuild` 命令 |
| 鸿蒙 | `harmonyApp/` | 构建 Debug HAP 并运行 `node --test tests/*.test.mjs`（见 [harmonyApp/README.md](harmonyApp/README.md)） |
| 共享层（Android/iOS） | `shared/` | Mac 完整 Xcode 下运行 `./gradlew :shared:check` 与 iOS 编译检查（见 [shared/README.md](shared/README.md)） |
| 共享层（鸿蒙目标） | `ohosShared/` | 设置 `DEVECO_SDK_HOME` 后运行 `./gradlew :shared:syncOhosDebug` |
| 云函数 | 仓库根目录 | `node --test cloudfunctions/test/*.test.js` |
| v1 SQL 原型基线 | 仓库根目录 | `python3 docs/architecture/test_schema.py` |

提交 PR 时请说明改动原因、影响平台、已跑通的验证命令及未覆盖的环境原因；涉及 UI 调整建议附浅色与深色截图。
