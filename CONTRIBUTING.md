# 参与 LazyNotes

欢迎提交问题、改进文档、补充测试或贡献代码。第一次参与可以从复现一个问题或按 [README](README.md) 在新环境运行项目开始。

## 反馈问题

先搜索[已有 Issue](https://github.com/a2open/LazyNotes/issues)。如果没有相同问题，请提供平台、系统版本、应用版本或提交号、复现步骤和预期结果。构建失败时请附上执行目录、命令和第一处报错。

请用虚构笔记复现，例如 `买牛奶 #购物`。公开截图和日志前请移除真实笔记、个人信息和凭据，勿上传本地数据库或签名文件。

## 修改代码

1. Fork 仓库，从 `main` 创建分支。涉及新功能、数据迁移或跨平台交互变化时，建议先对照[路线图](docs/roadmap.md)开 Issue 讨论。
2. 阅读[仓库约定](AGENTS.md)和涉及的子工程约定。共享业务规则与存储放在 [shared](shared/AGENTS.md)，原生界面分别放在 [androidApp](androidApp/AGENTS.md)、[iosApp](iosApp/AGENTS.md) 和 [harmonyApp](harmonyApp/AGENTS.md)。
3. 一次 PR 聚焦一个问题。修改行为时补充对应测试，修改界面时更新预览，涉及共享 API 时检查 Android、iOS 和鸿蒙的调用点及 [API 文档](shared/API.md)。

## 验证改动

按改动范围选择检查项。Gradle 命令在表中指定目录执行，Windows PowerShell 使用 `.\gradlew.bat`。

| 改动范围 | 工作目录 | 验证方式 |
| --- | --- | --- |
| Android | `androidApp/` | `./gradlew :app:assembleDebug`，按需运行 `./gradlew :app:lintDebug` |
| iOS | `iosApp/` | 按 [iOS 构建说明](iosApp/README.md)运行模拟器 |
| 鸿蒙 | `harmonyApp/` | 按[鸿蒙工程说明](harmonyApp/README.md)构建 Debug HAP，检查共享库自动同步，运行 `node --test tests/*.test.mjs` |
| 共享层 | `shared/` | 在配有完整 Xcode 的 Mac 上运行 `./gradlew :shared:check`，并按[共享层说明](shared/README.md)检查 iOS 编译 |
| v1 SQL 设计 | 仓库根目录 | `python3 docs/architecture/test_schema.py` |

涉及笔记流程时，可在测试设备上断网发送两条带不同标签的笔记，重启后搜索并定位其中一条，编辑正文后确认另一条未受影响。

提交 PR 时请说明改动原因、影响平台和验证结果。未能运行的检查请写明原因。界面变化建议附浅色与深色截图。
