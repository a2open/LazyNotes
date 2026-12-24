# v0.3 · 01 正文与标签限制任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [x] 01.1　在 commonTest 固定 999／1,000／1,001 字、组合音标、家庭 Emoji、国旗、缩进和换行样例
- [x] 01.2　复用 parseNewNote 和 tagNameKey，提供共享校验结果
- [x] 01.3　TimelineStore 与 NoteTagEditorStore 在提交前复核实际保存值
- [x] 01.4　两端 TimelineComposer 和 NoteTagEditor 接入计数与禁用状态，补浅色、深色和超限预览

## 验证记录

基于 `ad5cff1`，Windows、JBR 21。

- 01.1、01.3　从 shared 运行 `./gradlew --offline :shared:testAndroidHostTest`，56 项通过。新增 NoteInputTest、TimelineStoreTest 和 TagStoreTest 用例覆盖字数、标签、草稿保留、修正后单次写入和历史长文。
- 01.2　两端共用 [Unicode 17 扩展字素簇规则](https://www.unicode.org/reports/tr29/tr29-47.html#Grapheme_Cluster_Boundaries)。将编译后的 JVM 计数函数与[官方测试数据](https://www.unicode.org/Public/17.0.0/ucd/auxiliary/GraphemeBreakTest.txt)逐码点前缀比对，766 组、1,990 个前缀通过。2026-12-24 在 macOS 上基于 `0ebb029` 补跑 `:shared:connectedAndroidDeviceTest`（Android 16 模拟器）与 `:shared:iosSimulatorArm64Test`（iOS 模拟器），`NoteInputTest`、`TagParserTest`、`TagStoreTest`、`TimelineStoreTest` 双端一致通过。
- 01.4　2026-12-24 在 macOS 上通过 Android Compose Preview 渲染 `TimelineComposerOverLimitPreview` 与 `NoteTagEditorOverLimitPreview`（浅色、深色超限预览均正常），并完成 iOS 模拟器 Swift Export 编译链接、`-checkTimelineStore`（`TS13 Swift Export OK`、`ST08 Swift Export OK`）与浅色/深色启动。双端原生交互验收已由人工完成。
