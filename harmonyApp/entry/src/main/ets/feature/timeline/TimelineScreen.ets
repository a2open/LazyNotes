import { TimelineActions } from './TimelineActions';
import { showTimelineConfirmationDialog } from './components/TimelineDialogs';
import { TimelineDraft } from './TimelineDraft';
import type { NoteRow } from '../../../cpp/types/libkn/ffi_export';
import { TimelineError, ViewState } from '../../core/generated/SharedEnums';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { ReadErrorBanner, StateEmptyView, StateLayout } from '../../ui/layout/StateLayout';
import { sampleRows, savingRows } from './TimelinePreviewFixtures';
import { TimelineList } from './components/TimelineList';
import { TimelineComposer } from './components/TimelineComposer';

/** 游客时间线。预览只传静态数据，不初始化原生会话。 */
@ComponentV2
export struct TimelineScreen {
  @Param rows: NoteRow[] = [];
  @Require @Param viewState: ViewState;
  @Param showReadErrorBanner: boolean = false;
  @Param loading: boolean = false;
  @Param error: TimelineError | null = null;
  @Param editingId: string | null = null;
  @Param confirming: boolean = false;
  @Param scroll: string | null = null;
  @Require @Param draft: TimelineDraft;
  @Param canWrite: boolean = false;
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
  timelineTopBar() {
    PageTopBar({ title: '懒人笔记' }) {
      Button({ type: ButtonType.Normal }) {
        Image($r('app.media.more'))
          .width(20)
          .height(20)
          .fillColor($r('app.color.ink'))
      }
      .width(44)
      .height(44)
      .borderRadius(8)
      .backgroundColor(Color.Transparent)
      .accessibilityText('更多')
      .onClick(() => this.actions.onOpenProfile())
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
      rows: this.rows,
      canWrite: this.canWrite,
      editingId: this.editingId,
      scroll: this.scroll,
      onOpenProfile: this.actions.onOpenProfile,
      onRequestEdit: this.actions.onRequestEdit,
      onEditTags: this.actions.onEditTags,
      onDeleteNote: this.actions.onDeleteNote,
      onRetrySave: this.actions.onRetrySave,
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
    TimelineScreen({ viewState: ViewState.Success, draft: this.draft, canWrite: true, rows: sampleRows })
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
