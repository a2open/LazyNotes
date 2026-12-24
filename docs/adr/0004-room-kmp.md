# Android 与 iOS 使用 Room KMP 存储本地数据

从 v0.1 起，Android 与 iOS 在 KMP 共享数据层使用 AndroidX Room。两端复用数据模型、查询和迁移规则，各设备独立保存本地数据库。笔记的离线保存和检索依赖本地数据库，v0.3 起通过 CloudBase 同步账号数据。

双端验收需分别覆盖断网写入、重启读取和版本升级后历史笔记保留。
