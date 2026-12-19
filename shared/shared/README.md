# :shared 模块

| 源集 | v0.1 职责 |
|---|---|
| commonMain | TimelineStore、NoteRepository、Room Entity 与 DAO |
| androidMain | Android 本地数据库路径和平台构造入口 |
| iosMain | iOS 本地数据库路径和 Swift 可取消订阅桥接 |
| commonTest | 时间分组、输入、编辑、删除、异常和并发测试 |

共享库向上提供数据和行为，保持对两端应用模块零依赖。Room 导出的版本化结构放在本模块的 schemas/。
