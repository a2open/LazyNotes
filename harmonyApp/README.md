# LazyNotes 鸿蒙工程

[v0.5](../docs/specs/v0.5/tasks.md) 复用 KMP 的时间线、标签、搜索、认证和个人资料逻辑。未配置 CloudBase 时可直接离线记录笔记。应用包名为 `com.lazynotes.ohos`。游客使用内置头像，不请求网络图片。测试只使用虚构数据。历史验收见[v0.4 任务清单](../docs/specs/v0.4/tasks.md)。

## 游客时间线

[EntryAbility](entry/src/main/ets/entryability/EntryAbility.ets) 在加载 [pages/Index.ets](entry/src/main/ets/pages/Index.ets) 后配置窗口键盘避让；根页面按 [IndexViewModel](entry/src/main/ets/pages/IndexViewModel.ets) 的会话就绪状态挂载 [AppNavigation](entry/src/main/ets/navigation/AppNavigation.ets)，由 [AppNavigator](entry/src/main/ets/navigation/AppNavigator.ets) 维护唯一导航栈并按会话代次同步首页。[TimelineRoute](entry/src/main/ets/feature/timeline/TimelineRoute.ets) 是首个目的页，持有唯一的 [TimelineViewModel](entry/src/main/ets/feature/timeline/TimelineViewModel.ets)。v0.4 的验证页和专用读写接口已移除，已有游客笔记沿用原数据库。

时间线、个人主页、个人信息、认证、搜索和标签管理共用 [PageTopBar](entry/src/main/ets/ui/component/PageTopBar.ets)。`NavDestination` 隐藏系统标题栏，页面直接指定标题、返回回调和右侧操作。顶栏背景延伸到状态栏。顶栏先测量两侧操作区，再按较宽一侧对称留白，标题单行居中，超长时显示省略号。

| 范围 | 状态归属和释放时机 |
| --- | --- |
| 应用进程 | [EntryAbility](entry/src/main/ets/entryability/EntryAbility.ets) 在 `onCreate` 调用 `kn.initialize(this.context.filesDir, this.context.cacheDir)` 绑定持久目录和缓存目录，创建进程级 [AppContainer](entry/src/main/ets/core/state/AppContainer.ets)（持有 `AccountStore`）并登记给根页面，同时初始化图片缓存；`onDestroy` 时关闭容器。共享层的 `ProcessNotes` 在首次使用时打开数据库，页面关闭后继续复用。 |
| 数据空间 | [currentNotesSource(accountStore)](../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/notes/OhosNotes.kt) 按传入的 `AccountStore` 在页面创建时固定当前游客或账号空间，延迟读取和重试都沿用该空间。切换身份时由根导航重建页面。 |
| 页面 | 构造时通过 `createTimelineStore(accountStore, replaceDraft)` 创建会话，显示时订阅、隐藏时退订并保留未提交的草稿、编辑目标和阅读位置，销毁时关闭会话。 |
| 状态订阅 | `observeTimeline(store, observer)` 交付时间线状态，`observeAccountIdentity(accountStore, observer)` 独立交付已保存的 `ProfileIdentity`。页面模型分别保存两个 `FlowSubscription`，隐藏时逐一调用 `cancel()`，恢复时重新订阅。会话关闭时取消剩余订阅。 |
| 时间标签 | 新建 Store 时初始化日历。页面显示和恢复时先由路由调用 `refreshTime()` 再订阅。页面可见时由 [TimeZoneObserver](entry/src/main/ets/core/time/TimeZoneObserver.ets) 监听系统时区变化并通知模型刷新，跨午夜由 Store 自动刷新。 |
| 组件 | 输入栏独立观察页面草稿，自行管理聚焦与 `TextAreaController` 光标定位。短列表按内容高度靠顶显示，超过一屏后通过 `stackFromEnd(true)` 从末尾布局，首屏和发送时按笔记 ID 定位。气泡管理长按菜单。 |

- 页面模型直接调用 `libkn.so` 的会话、订阅和草稿校验函数，通过计算属性调用生成的 `parseViewState` 和 `parseTimelineError`，首帧前返回加载状态和空错误。草稿直接持有共享层的 `ComposerFeedback`，输入、回填、清空及编辑模式切换均调用共享层的 `composerFeedback`。页面采用 ArkUI 状态管理 V2（`@ComponentV2`、`@ObservedV2`/`@Trace`、`@Param`/`@Event`/`@Local`/`@Monitor`/`@Computed`）：[TimelineViewModel](entry/src/main/ets/feature/timeline/TimelineViewModel.ets) 自身为 `@ObservedV2`，通过 `@Trace` 直接发布共享层的 `TimelineState` 和列表数组。首次回调前状态为 `null`，显示加载中并禁止写入。列表和草稿独立更新。页面模型持有草稿并提供业务方法。`TimelineRoute` 负责平台交互，将 [TimelineActions](entry/src/main/ets/feature/timeline/TimelineActions.ts) 绑定到页面模型的业务方法，并把事件和展示字段传给 `TimelineScreen`。
- 笔记行组件通过 `@Computed` 缓存 `parseSaveStatus(this.note.saveStatus)` 的转换结果。AKInterop 对同一枚举值可能返回不同的包装对象，不能用 `===` 比较其引用。组件使用 `SaveStatus.Failed` 等本地常量。
- [时间线会话](../shared/API.md#8-鸿蒙专用导出接口ohosmain)通过 `observer(state)` 直接交付 `TimelineState`。模型保存上一次快照，先调用 `sharesRowsWith` 判断是否能复用数组。首帧和列表引用改变时直接接收 `state.rows`，空数组清空列表。页面不再逐行转换，气泡按需读取共享 `NoteRow` 的正文、时间和标签，长按菜单由 `canShowMenu` 控制。[TimelineList](entry/src/main/ets/feature/timeline/components/TimelineList.ets) 使用 `Repeat` 懒加载模式，以笔记 `id` 为稳定键复用节点并在数据项变化时同步刷新气泡。
- [TimelineScreen](entry/src/main/ets/feature/timeline/TimelineScreen.ets) 组合顶栏、错误提示、列表、输入栏和原生确认框。[components](entry/src/main/ets/feature/timeline/components) 下的组件通过 `@Param` 接收数据、通过 `@Event` 上报事件。列表按共享层的 `viewState` 展示内容，`showReadErrorBanner` 控制读取失败横幅。编辑目标和滚动目标为空时保留 `null`。笔记行负责展示，只有气泡响应长按，点击菜单项时同步请求关闭浮窗并执行所选动作。
- [TimelineDraft](entry/src/main/ets/feature/timeline/TimelineDraft.ets) 使用 `@ObservedV2` 与 `@Trace` 持有正文、校验反馈与 `focusToken`。[TimelineComposer](entry/src/main/ets/feature/timeline/components/TimelineComposer.ets) 通过 `@Param` 接收同一实例并独立观察其字段，内部独立维护 `TextAreaController` 与焦点请求。会话构造时传入的 `replaceDraft(text)` 同步回填或清空输入，前台回填非空白编辑正文时递增草稿上的 `@Trace focusToken`，由输入栏通过 `@Monitor('draft.focusToken')` 在下一帧聚焦并将光标移至文末，行为与 Android、iOS 对齐。
- 动作调用（发送、编辑、删除、重试等）直接调用共享层 `TimelineStore` 的方法。页面隐藏期间编辑保存成功会立即清空草稿，恢复订阅后同步更新校验反馈。
- [TimelinePreviewFixtures](entry/src/main/ets/feature/timeline/TimelinePreviewFixtures.ts) 提供跨日、标签、保存中及失败示例。屏幕预览覆盖放弃草稿确认，笔记行预览覆盖编辑高亮和长按交互。

## 笔记标签编辑

时间线允许写入且 `NoteRow.canEditTags` 为真时，长按气泡可选择「标签」。[NoteTagEditor](entry/src/main/ets/feature/tags/NoteTagEditor.ets) 独立保留未添加的输入，支持多选、移除和新建。共享层接受名称后才清空输入，去重超过 9 项时仍可调整选择。

[TimelineRoute](entry/src/main/ets/feature/timeline/TimelineRoute.ets) 用目标笔记 ID 控制 `bindSheet`。面板使用 `SheetSize.FIT_CONTENT` 随内容增减高度，标题栏固定，滚动区最高 480 vp。通过 `onWritingChange` 接收写入状态。写入期间阻止系统返回、下滑和点击遮罩关闭面板。[NoteTagEditor](entry/src/main/ets/feature/tags/NoteTagEditor.ets) 独占 [NoteTagEditorViewModel](entry/src/main/ets/feature/tags/NoteTagEditorViewModel.ets)，在 `aboutToAppear` 中创建会话并订阅，在 `aboutToDisappear` 中退订并释放会话。面板未销毁时，切换前后台保留原订阅。分别监听 `writing` 和 `saved`。写入失败保留选择，保存成功直接收起面板，无需等待写入状态回调。气泡由数据库观察刷新。

[NoteTagEditor.ets](entry/src/main/ets/feature/tags/NoteTagEditor.ets) 内的私有组件 `NoteTagEditorContent` 组合顶栏、状态提示与 [NoteTagInputRow / NoteTagSelectionSection](entry/src/main/ets/feature/tags/components/NoteTagEditorSections.ets)，后者复用 `StateLayout` 与 `Repeat` 管理加载、失败重试及待新建/可选标签区。预览覆盖浅色多选、深色超限、非法名称、保存中、加载中、读取失败和笔记已不存在。[编辑器测试](tests/NoteTagEditor.test.mjs)覆盖首帧订阅、数组复用、写入与退场锁定、取消和保存后的释放顺序、展示状态计算以及子组件输入与选择派生逻辑。

## 个人主页

首页顶栏「更多」和气泡头像共用 `onOpenProfile`。`TimelineRoute` 在跳转前清除输入焦点，避免返回时键盘自动弹出。[AppNavigator](entry/src/main/ets/navigation/AppNavigator.ets) 使用 `LaunchMode.MOVE_TO_TOP_SINGLETON` 复用栈中已有的个人主页。

[ProfileRoute](entry/src/main/ets/feature/profile/ProfileRoute.ets)、时间线与标签管理都是 `NavDestination`。各页面在 `onShown` 时调用 `startObserving()`、在 `onHidden` 时调用 `stopObserving()`，出栈时调用 `close()` 关闭自己的会话。返回按钮与系统返回共用同一个栈，时间线保留原有草稿、编辑目标和列表位置。

[ProfileViewModel](entry/src/main/ets/feature/profile/ProfileViewModel.ets) 在主页调用 [createProfileStore(accountStore, true, true)](../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/profile/OhosProfile.kt)。`observeProfile` 的回调接收一个 `ProfileState`，主页从 `state.identity` 读取身份，从 `state.stats` 读取当前空间统计。只计算已入库的笔记和仍有关联的标签。首次读取和重试期间均显示「统计加载中…」，只有读取失败时才显示「重试」按钮。重试沿用原会话。未接入的菜单入口保持隐藏。

在 DevEco Studio 打开 [ProfileScreen.ets](entry/src/main/ets/feature/profile/ProfileScreen.ets)，可查看游客浅色、深色、零计数和已登录预览。[ProfileHeaderCard](entry/src/main/ets/feature/profile/components/ProfileHeaderCard.ets) 通过 `UserAvatar` 展示头像，并显示称呼、游客说明或登录邮箱、笔记数与标签数。[ActionRow](entry/src/main/ets/ui/component/ActionRow.ets) 支持可选图标、右侧摘要和禁用状态。

主页只展示 [ProfileActions](entry/src/main/ets/feature/profile/ProfileActions.ts) 中提供了回调的入口。搜索和标签管理共用一个分组，两项都可用时才显示分隔线。浅色和深色预览用虚构统计和空回调展示完整菜单，零计数预览仅显示身份卡片。卡片另有加载和读取失败预览，均不创建原生会话。

### 个人信息

已登录用户点击身份行进入 [ProfileInfoRoute](entry/src/main/ets/feature/profile/ProfileInfoRoute.ets)。该页通过 `ProfileViewModel(accountStore, false, false)` 调用 `createProfileStore(accountStore, false, false)`，独立订阅资料与编辑状态，跳过主页已有的统计查询。[ProfileInfoScreen](entry/src/main/ets/feature/profile/ProfileInfoScreen.ets) 展示只读邮箱、头像和昵称摘要，按 `canEditProfile` 启用编辑入口。

昵称草稿只在[编辑弹窗](entry/src/main/ets/feature/profile/components/ProfileDialogs.ets)中展示。保存后，主页读取 `displayName`，时间线读取 `timelineTitle` 和 `avatarPath`，资料变化无需重读笔记列表。清空或保存纯空白昵称后，首页和主页分别显示「懒人笔记」和「懒人」。主动填写「懒人」时两处均显示「懒人」。

## 注册与登录

按[仓库说明](../README.md#cloudbase-开发环境可选)配置本地 CloudBase 国内站环境并重新构建。仅已配置环境的游客在「个人主页」看到「登录/注册」。首次请求时创建 Ktor Curl 客户端，在应用沙箱保存随机安装标识。网络权限由 [entry](entry/src/main/module.json5) 声明。

[AuthRoute](entry/src/main/ets/feature/auth/AuthRoute.ets) 通过 [AuthViewModel](entry/src/main/ets/feature/auth/AuthViewModel.ets) 在构造时创建共享 `AuthStore`，显示时订阅、隐藏时取消订阅，恢复时接收最新倒计时和输入，出栈时释放表单。[AuthScreen](entry/src/main/ets/feature/auth/AuthScreen.ets) 的预览只使用虚构数据。

- 邮箱密码登录和邮箱验证注册共用表单。切换时保留邮箱、清空密码。更换邮箱会使旧验证码失效。
- 发码期间禁止提交注册，成功发码后等待 60 秒才能重发。重发成功时清空旧码、保留密码，输入新码后可提交。重发失败时保留原会话和输入。
- 密码键盘的完成键和主按钮共用提交条件。注册时可跳过昵称和头像。`AuthStore.updateNickname` 更新昵称及长度校验，`replaceAvatar` 暂存预选头像，`clearAvatar` 移除预选头像。选图期间禁止切换模式和提交，注册核验通过后由账号会话保存资料。
- 从提交登录或注册到访问核验结束，页面锁定表单、隐藏顶栏返回按钮并拦截系统返回。失败后恢复返回和编辑，按共享错误类型提示用户更正或重试。发码和重发倒计时期间仍可返回。
- [IndexViewModel](entry/src/main/ets/pages/IndexViewModel.ets) 在根页面挂载时订阅 [observeSessionNavigation](../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/account/OhosAccount.kt) 与 `observeGuestMergeDialog`，在本地身份就绪后发布会话状态。[Index](entry/src/main/ets/pages/Index.ets) 就绪后挂载单实例 [AppNavigation](entry/src/main/ets/navigation/AppNavigation.ets)，由 [AppNavigator](entry/src/main/ets/navigation/AppNavigator.ets) 监听会话代次：同一会话续期保留原页面和草稿，切换身份时清空旧栈、重建时间线并使旧页面句柄失效。退出、注销与游客合并弹窗（[GuestMergeDialog](entry/src/main/ets/feature/auth/components/GuestMergeDialog.ets)）均由根页面持有，独立于导航栈切换。
- 冷启动时从系统关键资产读取会话凭据，从应用持久目录读取对应账号的资料快照。确定本地身份后即可进入时间线，无需等待网络核验。登录后若本机存在游客笔记，弹出目标邮箱与数量确认弹窗：确认后在单事务内迁入账号空间并清空游客源，拒绝则保留游客笔记。

本次使用的 CloudBase 免费体验环境只允许同一账号保留一个会话。另一台设备登录后，原设备在续期或冷启动核验时可能提示重新登录，本地笔记仍可读。复验时先检查单端冷启动，再交替登录两台设备，核对账号空间和同步游标。参见[环境配置](../cloudfunctions/README.md)和[实测记录](../docs/specs/v0.5/tasks.md#05-发布前验收)。

注销弹窗打开时会暂时禁用资料编辑，账号与安全页不提示重新登录。服务端已冻结账号但清理中断时，可选「稍后处理」，再从个人主页「继续清理注销账号」恢复。清理完成前不显示重新登录和手动同步入口。

## 文字与标签同步

已登录账号的笔记与标签先保存到本机。共享层按账号维护待发队列，上传成功后按回执出队，再从上次游标增量拉取。临时失败保留原操作并退避重试。时间线和主页统计通过本地数据库观察更新。

[EntryAbility](entry/src/main/ets/entryability/EntryAbility.ets) 在回到前台时调用 `accountStore.requestSync()`。仅当 `accountStore.isConfigured` 为真时，才通过 [NetworkSyncObserver](entry/src/main/ets/core/network/NetworkSyncObserver.ets) 监听默认网络。监听需要 `ohos.permission.GET_NETWORK_INFO`。网络从不可用或未通过校验恢复到同时具备 `INTERNET` 和 `VALIDATED` 时唤醒同步，Ability 销毁时注销监听并关闭 `accountStore`。

已登录用户可在个人主页点击「手动同步」。同步期间禁用入口，失败后显示「重试同步」。两者都调用 `ProfileStore.requestManualSync()`。离线待核验时允许重连，凭据失效时提示重新登录。内容被拒和操作冲突分别显示「请检查标签或正文」和「同步异常，操作冲突」。

### 失败标记与冲突处理

| 时间线标记 | 点击行为 | 长按气泡 |
| --- | --- | --- |
| 本地保存失败，红色重试箭头 | `TimelineStore.retrySave(id)` 重试该笔记的本地写入 | 复制、重试、删除 |
| 本地已保存但云端同步失败，红色感叹号 | `accountStore.requestNoteSync()` 唤醒当前账号的笔记与标签同步 | 复制、编辑、标签、删除 |

[NoteRowItem](entry/src/main/ets/feature/timeline/components/NoteRowItem.ets) 分别读取 `saveStatus` 和 `syncFailed`。临时故障恢复后可点感叹号或主页「重试同步」。标签被永久拒绝时，关联笔记等待修正，无关操作仍可上传。在标签管理中重命名后，标签和关联笔记自动重传。

同一条笔记按云端成功接收编辑的顺序收敛。远端已删除时，编辑回执和拉取都能让本地移除笔记并保留删除记录。详见 [04.2 模拟验收](../docs/specs/v0.5/tasks.md#04-文字与标签同步)。

## 组合检索

顶栏搜索、个人主页「查看聊天记录」、气泡标签和标签管理共用 [SearchRoute](entry/src/main/ets/feature/search/SearchRoute.ets)。[SearchViewModel](entry/src/main/ets/feature/search/SearchViewModel.ets) 在构造时按预选标签为当前空间创建会话，显示时订阅、隐藏时退订，出栈时关闭。[共享层](../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/search/OhosSearch.kt) 观察本地已保存笔记，输入停顿 250 毫秒后查询，清空关键词立即按其余条件查询。条件变化取消旧查询，回调按序号排除迟到结果。

[SearchScreen](entry/src/main/ets/feature/search/SearchScreen.ets) 通过 [SearchKeywordField](entry/src/main/ets/feature/search/components/SearchKeywordField.ets) 上报关键词输入与清空事件，使用共享层的 `viewState` 和 `showReadErrorBanner`。刷新保留上次结果，读取失败时有旧结果则显示重试横幅，否则显示失败页。空态可清除条件，重试保留关键词。候选标签、已选 ID 和结果数组仅在引用变化时重新读取。[SearchResultList](entry/src/main/ets/feature/search/components/SearchResultList.ets) 按创建时间倒序展示正文、时间和标签。页面预览覆盖浅色、深色、加载、空态和失败，均使用虚构数据。

普通返回只弹出搜索页。仅当 `canSelectResult` 为真时，搜索页才通过 `onFinishToTimeline` 回传 [SelectedNoteResult](entry/src/main/ets/feature/search/SelectedNoteResult.ts)。[AppNavigator](entry/src/main/ets/navigation/AppNavigator.ets) 在回调中调用 `popToName`，将结果直接交给原时间线。[TimelineRoute](entry/src/main/ets/feature/timeline/TimelineRoute.ets) 在原生 `onResult` 中按类型接收结果，通过原会话调用 `locateNote`。列表按 `readyScrollRequest` 在下一帧定位，搜索对齐笔记开头，首屏和发送对齐末尾。回执后由共享层维护 1.5 秒高亮和目标缺失提示，定位不改变编辑状态或草稿。

点击已保存气泡的标签或标签管理行时，通过导航参数传递稳定 ID，首轮查询即预选标签。[SearchTagFilters](entry/src/main/ets/feature/search/components/SearchTagFilters.ets) 的快捷行与[全部标签面板](entry/src/main/ets/feature/search/components/SearchTagSheetContent.ets)共用选择，多个标签取交集，未分类与标签互斥。保存前没有 ID 的标签不可点击。

[SearchDateFilters](entry/src/main/ets/feature/search/components/SearchDateFilters.ets) 提供全部日期、今天、近 7 天、近 30 天和自定义日期。原生日期选择器确认后提交年月日。未填全或倒置时保留草稿，查询沿用上次有效范围。切换预设保留草稿，重置或清除条件时才清空。[本地日历](../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/platform/OhosCalendar.kt) 按当地零点计算起日和止日次日的边界。共享层在午夜更新日期筛选范围，页面恢复时重新校准。结果行按读取到的创建时间显示，搜索页不监听系统时区变化。

## 标签管理

从个人主页进入[标签管理](entry/src/main/ets/feature/tags/TagManagementRoute.ets)。[TagManagementViewModel](entry/src/main/ets/feature/tags/TagManagementViewModel.ets) 通过 [OhosTags.kt](../shared/shared/src/ohosMain/kotlin/com/lazynotes/shared/tags/OhosTags.kt) 订阅当前空间的标签。Room 按已保存的笔记去重计数，草稿和保存失败的气泡不计入。改名输入和重试时通过 `sharesTagsWith` 复用未变化的数组。

[TagManagementScreen](entry/src/main/ets/feature/tags/TagManagementScreen.ets) 按标签 ID 懒加载列表。与时间线共用[加载、空态、失败占位和重试横幅](entry/src/main/ets/ui/layout/StateLayout.ets)。首次读取失败时整页提示重试，已有标签时保留列表，在上方显示重试横幅。页面提供浅色、深色窄屏和各读取状态的虚构预览。

每行的「重命名」和「删除」将标签 ID 交给共享层。[TagManagementScreen](entry/src/main/ets/feature/tags/TagManagementScreen.ets) 统一承载列表、缺失提示与弹窗状态，复用公共组件 [AppDialogHost 和 AppDialogCard](entry/src/main/ets/ui/component/AppDialogs.ets) 通过 ArkUI 的 `presentCustomDialog` 与 `DialogController` 管理单实例原生窗口。系统处理遮罩、焦点和键盘避让，弹窗内的 [TagRenameDialogCard 和 TagDeleteDialogCard](entry/src/main/ets/feature/tags/components/TagManagementDialogs.ets) 直接随 V2 状态原位响应式刷新。改名冲突时保留输入，读取中断时可在弹窗内重试。删除时若关联数量发生变化，弹窗显示新数量并等待再次确认。虚构预览覆盖重名、读取重试、删除确认和数量变化。

取消按钮、点击遮罩与系统返回在允许关闭时请求共享层取消操作，写入期间锁定关闭。弹窗快照清空或页面销毁时，宿主通过 `DialogController` 关闭原生窗口。

## 图片与头像

- [UserAvatar](entry/src/main/ets/ui/component/UserAvatar.ets) 默认边长 39 vp、圆角 6 vp。传入 `avatarPath` 可显示本地头像或云端签名头像。空地址、加载中和加载失败均显示默认人像。
- 注册与个人信息页共用 [AvatarPicker](entry/src/main/ets/ui/image/AvatarCache.ets)。取消选择保留原头像。选中后按比例缩放至最长边不超过 512 像素，按 EXIF 方向校正，再写入 `cacheDir/avatars/avatar_*.jpg`。只向共享层传递缩略图的绝对路径。
- 系统选图期间页面可能暂停订阅。个人信息页收到结果时重新读取 `store.snapshot`，确认仍允许编辑且昵称弹窗已关闭后才调用 `replaceAvatar`。页面未接收的文件由选图器删除，移交后的文件由共享层管理。
- [AppImage](entry/src/main/ets/ui/component/AppImage.ets) 接收本地绝对路径、file URI 或 HTTP(S) 地址，底层使用 `ImageKnifeComponentV2` 与 `ImageKnifeOptionV2`，通过 `@Computed` 在来源或展示参数变化时派生加载配置。由调用方指定显示宽高，组件按显示区域降采样。普通图标继续使用 ArkUI 的 `Image`。两个组件均提供浅色和深色预览。
- [AppImageSource](entry/src/main/ets/ui/image/AppImageSource.ts) 解析加载地址和签名。[AppImageCache](entry/src/main/ets/ui/image/AppImageCache.ets) 统一配置 ImageKnifePro，内存上限为 64 MiB，磁盘上限为 50 MiB。沙箱文件只缓存解码结果。待上传的笔记图片应保存在持久目录。
- 云端头像路径为 `avatars/{uid}/{文件名}`，更换头像会生成新文件名。下载保留完整签名，缓存按域名和路径复用。其他图片保留查询参数。[原生缓存键生成器](entry/src/main/cpp/AppImageCache.cpp) 由 CMake 随 HAP 编译，内存缓存额外区分降采样和变换参数。
- ImageKnifePro 也会合并声明 `ohos.permission.INTERNET` 和 `ohos.permission.GET_NETWORK_INFO`。更新依赖时运行 `ohpm install`，再按下文构建。
- 头像使用 JPEG 或 PNG。[entry 打包配置](entry/build-profile.json5) 从 Arm64 和 x64 中排除 `libavif.so.16` 和 `libyuv.so`，ImageKnifePro 不再支持 AVIF。升级图片库时复查 HAP 内的库名和过滤规则。

## 构建

v0.5 的[工程配置](build-profile.json5)将最低安装版本从 API 17 提升至 HarmonyOS 6.0.0（API 20），目标 SDK 保持 26.0.1。API 17～19 设备无法安装新版。[NoteBubbleTags](entry/src/main/ets/feature/timeline/components/NoteBubbleTags.ets) 按每个标签实测宽度排布，短标签随内容收缩，过宽的单个标签内部折行。标签按 ID 和名称复用，入库或重命名后刷新点击事件和文字。见 [API 20 和 26 模拟器验收](../docs/specs/v0.5/tasks.md#05-发布前验收)。

[Gradle 工程结构与鸿蒙接入流程](../docs/architecture/gradle-ohos.md)用三张图说明共享库如何编译、文件同步到哪里，以及 ArkTS 如何调用 Kotlin。

**设备验证**　优先使用已连接的真机。先用 `devecocli device list` 确认目标，再通过 `devecocli run --module entry --device <设备序列号>` 安装并启动。使用 `devecocli ui layout` 和 `devecocli ui screenshot` 检查同一台设备的布局与实际画面。真机和模拟器的验证范围分别记录在[任务清单](../docs/specs/v0.5/tasks.md)中。

**日常开发**　保留 `harmonyApp/`、`ohosShared/` 与 `shared/` 的相邻目录结构。用 DevEco Studio 打开 `harmonyApp/`，完成依赖安装和签名配置，选择 Debug 运行 `entry`。首次构建或修改 Kotlin 后，直接重新构建即可。无需预先执行 Gradle。

[entry 构建脚本](entry/hvigorfile.ts)让 ArkTS 编译和动态库处理共同等待 `:entry:syncOhosDebug`。[同步脚本](hvigor/syncOhosDebug.ts)调用 `ohosShared/` 中的 Gradle Wrapper，自动传入当前 SDK 路径。若 `JAVA_HOME` 缺失或指向无效目录，脚本会尝试为 Gradle 子进程选用 SDK 旁的 `jbr/`。每次 Debug 打包都由 Gradle 检查变更，未变化的编译、链接任务可显示 `UP-TO-DATE`。同步失败会中止构建，请先检查日志中的 Gradle 错误。

**共享枚举**　修改 Kotlin 导出的枚举后，重新构建 Debug HAP，核对并提交 [SharedEnums.ts](entry/src/main/ets/core/generated/SharedEnums.ts) 的变化。无需维护名单，请勿手改生成文件。单独运行 Gradle 不会更新该文件，详见[共享枚举如何生成](../docs/architecture/gradle-ohos.md#共享枚举如何生成)。

**命令行构建**　在 `harmonyApp/` 下运行（macOS / Windows 均适用）：

```sh
devecocli build --modules entry --build-mode debug
```

也可以直接调用 Hvigor（需配置 `DEVECO_SDK_HOME` 与 DevEco 工具链）。以 macOS / Windows 为例：

```sh
# macOS（路径按实际 DevEco Studio 安装位置调整）
export DEVECO_SDK_HOME="/Applications/DevEco-Studio.app/Contents/sdk"
cd harmonyApp
ohpm install
hvigorw --mode module -p product=default -p module=entry@default -p buildMode=debug assembleHap
```

```powershell
# Windows PowerShell
$studio = 'D:\devecostudio\DevEco Studio'
$env:JAVA_HOME = "$studio\jbr"
$env:DEVECO_SDK_HOME = "$studio\sdk"
$env:PATH = "$studio\tools\node;$studio\tools\ohpm\bin;$studio\tools\hvigor\bin;$studio\sdk\default\openharmony\toolchains;$env:PATH"

Set-Location harmonyApp
ohpm.bat install
if ($LASTEXITCODE -ne 0) { throw '鸿蒙依赖安装失败' }
hvigorw.bat --mode module -p product=default -p module=entry@default -p buildMode=debug assembleHap
```

- `syncOhosDebug` 会链接 Arm64 和 x64，分别核对 Room 六表 v1 及 ArkTS 声明，再向 `entry/libs` 写入各自的 `libkn.so` 和 SDK 的 `libc++_shared.so`。生成的声明放在 `entry/src/main/cpp/types/libkn`。
- 默认生成 `entry/build/default/outputs/default/entry-default-unsigned.hap`。调试时用 DevEco Studio 打开本目录，在 Signing Configs 中配置本地签名，选择匹配架构的设备运行 `entry`。签名文件及个人路径仅保留在本机。
- 如需单独排查共享库，保留上述环境变量，在 `ohosShared/` 运行 `.\gradlew.bat :shared:syncOhosDebug`。鸿蒙工程单独解析 CPF 和 AKInterop，不加载 SKIE，也不发布 Android 制品。

## 测试

在本目录用 DevEco Studio 自带的 Node.js 24 运行 `node --test tests/*.test.mjs`。构建测试使用临时 Wrapper 验证参数、环境变量和失败处理。页面模型测试覆盖重复提交、编辑校验切换、保存重试、草稿保留、整表替换、数组复用、读取失败恢复和退出页面。打开 `TimelineScreen.ets` 可预览浅色列表、深色编辑和错误恢复，`NoteBubbleTags.ets` 可预览短标签和窄屏折行。预览不打开数据库。

[应用启动测试](tests/EntryAbility.test.mjs)验证加载首页前已向共享层传入持久目录和缓存目录，加载后设置窗口键盘避让模式。[游客合并弹窗测试](tests/GuestMergeDialog.test.mjs)验证单窗口复用、合并中拦截关闭、失败重试原位刷新以及各状态文案映射。[导航生命周期测试](tests/NavigationLifecycle.test.mjs)执行 `Index` 的会话与合并弹窗订阅、[AppNavigation](entry/src/main/ets/navigation/AppNavigation.ets) 的路由分发与 [AppNavigator](entry/src/main/ets/navigation/AppNavigator.ets) 的会话代次控制。[测试容器](tests/navigationHarness.mjs)模拟单实例导航容器与页面栈，检查身份就绪前不创建时间线、取消登录保留草稿、登录或退出清空旧栈并使旧句柄失效、续期沿用原栈、A05 切号后释放旧账号全部页面会话，以及新会话不受旧草稿回调影响。

各 Route 的显示、隐藏和销毁回调覆盖认证入口显隐、表单恢复、重复提交拦截，以及提交期间拦截顶栏和系统返回、失败后恢复返回。往返个人主页、个人信息、标签管理和切换前后台时，检查时间线会话复用、可见页订阅数、时区监听和出栈释放。测试模拟系统事件和原生库，实际转场仍需在设备上验证。

[选图器测试](tests/AvatarPicker.test.mjs)用模拟系统接口覆盖取消、重复选择、缩放与方向校正、编码失败和页面退出后的文件清理。[时间线模型测试](tests/TimelineViewModel.test.mjs)检查资料刷新时笔记数组与草稿保持不变。

[标签管理测试](tests/TagManagementViewModel.test.mjs)覆盖读取失败与恢复、数组复用、计数刷新、改名冲突、删除数量变化和列表清空。[通用弹窗宿主测试](tests/AppDialogHost.test.mjs)与[标签弹窗测试](tests/TagManagementDialogs.test.mjs)验证单窗口复用、动态关闭拦截、响应式卡片分发、打开失败回退及分拆卡片的错误文案边界。[鸿蒙 Room 测试](../shared/shared/src/ohosTest/kotlin/com/lazynotes/shared/notes/OhosNotesTest.kt)验证账号隔离、写入回滚、去重计数和最后一个关联消失后的空态。

[鸿蒙认证测试](../shared/shared/src/ohosTest/kotlin/com/lazynotes/shared/account/OhosAuthTest.kt)验证访问核验完成前仍是游客、退订和恢复表单以及无配置时禁用认证。[主页测试](tests/ProfileViewModel.test.mjs)覆盖身份、统计、隐藏、恢复、失败重试与出栈释放，并检查退订期间编辑权限变化时是否接收缩略图。[主页菜单测试](tests/ProfileActions.test.mjs)覆盖已登录时隐藏认证入口和四个可选入口的 16 种组合，检查内容分组、分隔线，以及替换或移除回调后旧操作行的点击行为。单独运行 `node --test tests/ProfileActions.test.mjs` 即可，无需启动模拟器。

在 `ohosShared/` 下使用 JDK 25 构建独立的 Room 测试程序（macOS / Linux 使用 `./gradlew`，Windows PowerShell 使用 `.\gradlew.bat`）：

```sh
./gradlew :shared:linkDebugTestOhosArm64 :shared:linkDebugTestOhosX64
```

测试程序位于 `shared/build/ohos/bin/ohosArm64/debugTest/test.kexe` 和 `shared/build/ohos/bin/ohosX64/debugTest/test.kexe`（相对 `ohosShared/`）。在允许执行测试程序的鸿蒙调试设备上，使用匹配架构的程序与 `libc++_shared.so`，将 `TMPDIR` 指向可写临时目录。每个用例独立建库并清理。若在 Mac 上链接时缺少 AKInterop 或 SQLite 符号，可先运行 `./gradlew :shared:compileTestKotlinOhosArm64 :shared:compileTestKotlinOhosX64` 检查两个架构的编译结果。编译结果与设备执行结果分别记录在 [v0.5 任务清单](../docs/specs/v0.5/tasks.md)。
