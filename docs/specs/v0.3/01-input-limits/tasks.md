# v0.3 · 01 正文与标签限制任务

[规格与验收条件](spec.md) · [实施顺序](plan.md)

- [x] 01.1　在 commonTest 固定 999／1,000／1,001 字、组合音标、家庭 Emoji、国旗、缩进和换行样例
- [ ] 01.2　复用 parseNewNote 和 tagNameKey，提供共享校验结果
- [x] 01.3　TimelineStore 与 NoteTagEditorStore 在提交前复核实际保存值
- [ ] 01.4　两端 TimelineComposer 和 NoteTagEditor 接入计数与禁用状态，补浅色、深色和超限预览

## 验证记录

基于 `ad5cff1`，Windows、JBR 21。01.2 和 01.4 已有实现，保留未勾选直到完成平台验证。

- 01.1、01.3　从 shared 运行 `./gradlew --offline :shared:testAndroidHostTest`，56 项通过。新增 NoteInputTest、TimelineStoreTest 和 TagStoreTest 用例覆盖字数、标签、草稿保留、修正后单次写入和历史长文。
- 01.2　两端共用 [Unicode 17 扩展字素簇规则](https://www.unicode.org/reports/tr29/tr29-47.html#Grapheme_Cluster_Boundaries)。将编译后的 JVM 计数函数与[官方测试数据](https://www.unicode.org/Public/17.0.0/ucd/auxiliary/GraphemeBreakTest.txt)逐码点前缀比对，766 组、1,990 个前缀通过。尚未在 Android API 26 和 iOS 18 上对照运行。
- 01.4　从 androidApp 运行 `./gradlew --offline :app:assembleDebug :app:testDebugUnitTest`，Debug APK 构建通过，应用模块无单元测试源。Android CLI 下载 gradle_pack.zip 时 TLS 握手失败，未生成预览图。没有可用模拟器或已连接设备。Windows 无法验证 Swift Export、SwiftUI 编译和预览。

## 待执行的原生验收

1. 双端分别粘贴 999 个汉字和一个家庭 Emoji，再追加一个字。确认 1,000 字时不显示字数，1,001 字时提示超出 1 字，提交禁用。删除末字后提示消失，只保存一条。检查中文输入法候选和光标。
2. 新建 1,000 字加独立标签，验证仅正文计数。编辑相同文本时井号和标签按原文计入。查看并删除历史长文。
3. 新建和标签面板分别检查大小写重复、9 个和 10 个不同标签。确认第十个仍可见，移除后恢复保存。关闭再进入检查已保存选择、未提交草稿及浅色和深色提示。
