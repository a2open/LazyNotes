import { TimelineActions } from './TimelineActions';
import { showTimelineConfirmationDialog } from './components/TimelineDialogs';
import { TimelineDraft } from './TimelineDraft';
import type { NoteRow, ScrollRequest } from '../../../cpp/types/libkn/ffi_export';
import { TimelineError, ViewState } from '../../core/generated/SharedEnums';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { ReadErrorBanner, StateEmptyView, StateLayout } from '../../ui/layout/StateLayout';
import { sampleRows, savingRows } from './TimelinePreviewFixtures';
import { TimelineList } from './components/TimelineList';
import { TimelineComposer } from './components/TimelineComposer';

/** 当前空间的时间线。预览只传静态数据，不初始化原生会话。 */
@ComponentV2
export struct TimelineScreen {
  @Param title: string = '懒人笔记';
  /** 当前身份的头像，未设置时使用内置人像。 */
  @Param avatarPath: string | undefined = undefined;
  @Param rows: NoteRow[] = [];
  @Require @Param viewState: ViewState;
  /** 已有列表数据时读取中断，在列表上方显示重试横幅，默认 false。 */
  @Param showReadErrorBanner: boolean = false;
  /** 读取或重试进行中，用于禁用顶部重试横幅，默认 false。 */
  @Param loading: boolean = false;
  /** 最近一次非读取失败错误（如保存失败、笔记已不存在），为 null 时不显示提示。 */
  @Param error: TimelineError | null = null;
  /** 当前正在编辑的笔记 ID，用于高亮对应气泡并切换输入区编辑态；为 null 表示新建模式。 */
  @Param editingId: string | null = null;
  /** 是否处于放弃草稿确认态；为 true 时弹出原生确认框并锁定输入区，默认 false。 */
  @Param confirming: boolean = false;
  /** 仅传入共享层允许执行的请求，空值保留当前位置。 */
  @Param scrollRequest: ScrollRequest | null = null;
  /** 搜索定位后短暂描边的笔记 ID，空值不影响编辑高亮。 */
  @Param highlightedId: string | null = null;
  /** 页面草稿对象，由底部输入区独立观察正文、校验反馈与聚焦令牌。 */
  @Require @Param draft: TimelineDraft;
  /** 当前是否允许发送、编辑、删除及重试保存，默认 false（只读）。 */
  @Param canWrite: boolean = false;
  /** 是否正在提交编辑写入；为 true 时锁定底部输入区，默认 false。 */
  @Param writing: boolean = false;
  @Param actions: TimelineActions = new TimelineActions();

  @Monitor('confirming')
  onConfirmingChange(): void {
    this.showConfirmation();
  }

  private showConfirmation(): void {
    if (!this.confirming) {
      return;
    }
    showTimelineConfirmationDialog(this.getUIContext(),
      this.actions.onConfirmDiscardDraft, this.actions.onDismissDiscardConfirmation);
  }

  @Builder
  private topBarButton(icon: Resource, label: string, action: () => void) {
    Button({ type: ButtonType.Normal }) {
      Image(icon)
        .width(20)
        .height(20)
        .fillColor($r('app.color.ink'))
    }
    .width(44)
    .height(44)
    .borderRadius(8)
    .backgroundColor(Color.Transparent)
    .accessibilityText(label)
    .onClick(action)
  }

  @Builder
  timelineTopBar() {
    PageTopBar({ title: this.title }) {
      this.topBarButton($r('app.media.search'), '搜索', this.actions.onOpenSearch)
      this.topBarButton($r('app.media.more'), '更多', this.actions.onOpenProfile)
    }
  }

  @Builder
  timelineError() {
    if (this.showReadErrorBanner) {
      ReadErrorBanner({ loading: this.loading, onRetry: this.actions.onRetryRead })
    } else if (this.error && this.error !== TimelineError.ReadFailed) {
      Text(this.error === TimelineError.MissingNote ? '笔记已不存在' : '保存失败，请重试')
        .fontSize(14)
        .fontColor($r('app.color.error'))
        .padding(8)
    }
  }

  @LocalBuilder
  private emptyTimelineState() {
    StateEmptyView({
      title: '记录此刻的想法',
      description: '像给自己发消息一样，随手记下生活。',
      icon: $r('app.media.timeline_empty')
    })
  }

  @LocalBuilder
  private timelineList() {
    TimelineList({
      avatarPath: this.avatarPath,
      rows: this.rows,
      canWrite: this.canWrite,
      editingId: this.editingId,
      scrollRequest: this.scrollRequest,
      highlightedId: this.highlightedId,
      onOpenProfile: this.actions.onOpenProfile,
      onTagClick: this.actions.onOpenTagSearch,
      onRequestEdit: this.actions.onRequestEdit,
      onEditTags: this.actions.onEditTags,
      onDeleteNote: this.actions.onDeleteNote,
      onRetrySave: this.actions.onRetrySave,
      onRetrySync: this.actions.onRetrySync,
      onAcknowledgeScroll: this.actions.onAcknowledgeScroll
    })
  }

  build() {
    Column() {
      this.timelineTopBar()
      this.timelineError()
      StateLayout({
        state: this.viewState,
        onRetry: this.actions.onRetryRead,
        empty: this.emptyTimelineState,
        content: this.timelineList
      })
        .layoutWeight(1)
        .padding({ left: 13, right: 13 })
        .backgroundColor($r('app.color.background'))
      TimelineComposer({
        draft: this.draft,
        editing: this.editingId !== null,
        locked: this.writing || this.confirming,
        canSave: this.canWrite,
        onChange: this.actions.onUpdateDraft,
        onSubmit: this.actions.onSubmitNote,
        onCancelEdit: this.actions.onCancelEdit
      })
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.surface'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.BOTTOM])
    .onAppear(() => this.showConfirmation())
  }
}

@Preview({ title: '跨日与长标签', colorMode: 'light' })
@ComponentV2
struct TimelineLightPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ title: '小满', viewState: ViewState.Success, draft: this.draft, canWrite: true, rows: sampleRows })
  }
}

@Preview({ title: '编辑', colorMode: 'dark' })
@ComponentV2
struct TimelineDarkPreview {
  private readonly draft: TimelineDraft = new TimelineDraft(sampleRows[0].body, {
    showSubmit: true,
    canSubmit: true,
    counter: null,
    tagsOnly: false,
    warning: false
  });

  build() {
    TimelineScreen({
      viewState: ViewState.Success,
      rows: sampleRows,
      canWrite: true,
      editingId: sampleRows[0].id,
      draft: this.draft
    })
  }
}

@Preview({ title: '加载中', colorMode: 'light' })
@ComponentV2
struct TimelineLoadingPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ viewState: ViewState.Loading, loading: true, draft: this.draft })
  }
}

@Preview({ title: '首次打开', colorMode: 'light' })
@ComponentV2
struct TimelineEmptyPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ viewState: ViewState.Empty, draft: this.draft, canWrite: true })
  }
}

@Preview({ title: '读取失败', colorMode: 'dark' })
@ComponentV2
struct TimelineReadFailedPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ viewState: ViewState.Failure, draft: this.draft, error: TimelineError.ReadFailed })
  }
}

@Preview({ title: '保存中与重试', colorMode: 'light' })
@ComponentV2
struct TimelineSavingPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ viewState: ViewState.Success, draft: this.draft, canWrite: true, rows: savingRows })
  }
}

@Preview({ title: '保留列表重试', colorMode: 'dark' })
@ComponentV2
struct TimelineReadOnlyPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({
      viewState: ViewState.Success,
      draft: this.draft,
      rows: sampleRows,
      showReadErrorBanner: true,
      error: TimelineError.ReadFailed
    })
  }
}

@Preview({ title: '放弃草稿', colorMode: 'light' })
@ComponentV2
struct TimelineConfirmationLightPreview {
  private readonly draft: TimelineDraft = new TimelineDraft('未发送的想法');

  build() {
    TimelineScreen({ viewState: ViewState.Success, rows: sampleRows, confirming: true, draft: this.draft })
  }
}

@Preview({ title: '切换编辑目标', colorMode: 'dark' })
@ComponentV2
struct TimelineConfirmationDarkPreview {
  private readonly draft: TimelineDraft = new TimelineDraft('正在修改的正文');

  build() {
    TimelineScreen({
      viewState: ViewState.Success,
      rows: sampleRows,
      confirming: true,
      editingId: sampleRows[0].id,
      draft: this.draft
    })
  }
}

@Preview({ title: '检索定位与未发送草稿', colorMode: 'light' })
@ComponentV2
struct TimelineLocatedPreview {
  private readonly draft: TimelineDraft = new TimelineDraft('记得带相机');

  build() {
    TimelineScreen({
      viewState: ViewState.Success,
      rows: sampleRows,
      highlightedId: sampleRows[1].id,
      draft: this.draft
    })
  }
}

@Preview({ title: '检索目标已删除', colorMode: 'dark' })
@ComponentV2
struct TimelineMissingPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({
      viewState: ViewState.Empty,
      error: TimelineError.MissingNote,
      draft: this.draft
    })
  }
}
