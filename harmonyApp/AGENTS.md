# LazyNotes 鸿蒙

## 鸿蒙工具选择

- 鸿蒙开发与验证优先使用 `deveco-cli` 技能及 `devecocli` 命令，参数不确定时查看对应子命令的 `--help`。无法满足需求时再使用其他工具。
- 查询 ArkTS、ArkUI 和 HarmonyOS API 时，优先使用 `devecocli docs` 查阅官方文档，注意工程的 API 版本兼容性。

## ArkUI 与状态管理

- 开发、重构或审核生产代码中的 ArkUI 时，使用 `hmos-arkui-develop-skill` 技能，避免过度优化。仅涉及测试或构建配置时无需使用。
- 页面入口将生命周期事件交给页面模型，由模型管理原生会话和订阅。页面隐藏时暂停观察，重新显示时恢复，退出时释放会话。
- 展示组件通过属性接收数据，通过回调上报事件。使用 ArkUI `@Preview` 和虚构数据预览，不初始化原生会话。

## UI 验证

- 修改 UI 后，优先使用 DevEco CLI 在模拟器或调试设备上运行并检查实际效果。
- 使用 `devecocli ui layout` 检查控件层级和交互状态，使用 `devecocli ui screenshot` 检查视觉效果。截图后必须实际查看图片。

## 构建与验证

- 按[鸿蒙工程说明](README.md)构建 Debug HAP。Hvigor 自动调用相邻的 `shared/` 工程同步共享库和 ArkTS 声明，不要将 `ohos=true` 写入 `gradle.properties`。
- 在 `harmonyApp/` 下使用 DevEco Studio 自带的 Node.js 24 运行 `node --test tests/*.test.mjs`。
- 修改或单独验证 KMP 共享层时，同时遵循 [shared/AGENTS.md](../shared/AGENTS.md)。
