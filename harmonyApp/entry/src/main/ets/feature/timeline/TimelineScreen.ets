import { TimelineActions } from './TimelineActions';
import { showTimelineConfirmationDialog } from './components/TimelineDialogs';
import { TimelineDraft } from './TimelineDraft';
import { NoteRow } from './TimelineModels';
import { sampleRows, savingRows } from './TimelinePreviewFixtures';
import { TimelineList } from './components/TimelineList';
import { ComposerFocusController, TimelineComposer } from './components/TimelineComposer';

/** 游客时间线。预览只传静态数据，不初始化原生会话。 */
@ComponentV2
export struct TimelineScreen {
  @Param rows: NoteRow[] = [];
  @Param loading: boolean = false;
  @Param error: string = '';
  @Param editingId: string = '';
  @Param confirming: boolean = false;
  @Param scroll: string = '';
  @Require @Param draft: TimelineDraft;
  @Param canWrite: boolean = false;
  @Param writing: boolean = false;
  /** 可选输入栏聚焦控制器，预览场景可省略。 */
  @Param inputFocus: ComposerFocusController | undefined = undefined;
  @Param actions: TimelineActions = new TimelineActions();

  @Computed
  get hasReadError(): boolean {
    return this.error === 'ReadFailed';
  }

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
    Text('懒人笔记')
      .fontSize(17)
      .fontWeight(600)
      .fontColor($r('app.color.ink'))
      .height(54)
      .width('100%')
      .textAlign(TextAlign.Center)
    Divider().strokeWidth(0.5).color($r('app.color.divider'))
  }

  @Builder
  timelineError() {
    if (this.hasReadError && this.rows.length > 0) {
      Button('加载失败，点击重试', { type: ButtonType.Normal })
        .width('100%')
        .fontSize(14)
        .fontColor($r('app.color.error'))
        .backgroundColor($r('app.color.field'))
        .enabled(!this.loading)
        .onClick(this.actions.onRetryRead)
    } else if (this.error && !this.hasReadError) {
      Text(this.error === 'MissingNote' ? '笔记已不存在' : '保存失败，请重试')
        .fontSize(14).fontColor($r('app.color.error')).padding(8)
    }
  }

  build() {
    Column() {
      this.timelineTopBar()
      this.timelineError()
      TimelineList({
        rows: this.rows,
        loading: this.loading,
        readFailed: this.hasReadError,
        canWrite: this.canWrite,
        editingId: this.editingId,
        scroll: this.scroll,
        onRequestEdit: this.actions.onRequestEdit,
        onDeleteNote: this.actions.onDeleteNote,
        onRetrySave: this.actions.onRetrySave,
        onRetryRead: this.actions.onRetryRead,
        onAcknowledgeScroll: this.actions.onAcknowledgeScroll
      }).layoutWeight(1)
      TimelineComposer({
        draft: this.draft,
        editingId: this.editingId,
        locked: this.writing || this.confirming,
        canSave: this.canWrite,
        inputFocus: this.inputFocus,
        onChange: this.actions.onUpdateDraft,
        onSubmit: this.actions.onSubmitNote,
        onCancelEdit: this.actions.onCancelEdit
      })
    }.width('100%').height('100%').backgroundColor($r('app.color.surface'))
    .onAppear(() => this.showConfirmation())
  }
}

@Preview({ title: '跨日与长标签', colorMode: 'light' })
@ComponentV2
struct TimelineLightPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ draft: this.draft, canWrite: true, rows: sampleRows })
  }
}

@Preview({ title: '编辑', colorMode: 'dark' })
@ComponentV2
struct TimelineDarkPreview {
  private readonly draft: TimelineDraft = new TimelineDraft(sampleRows[0].body, {
    showSubmit: true,
    canSubmit: true,
    counter: '',
    tagsOnly: false,
    warning: false
  });

  build() {
    TimelineScreen({
      rows: sampleRows,
      canWrite: true,
      editingId: sampleRows[0].id,
      draft: this.draft
    })
  }
}

@Preview({ title: '首次打开', colorMode: 'light' })
@ComponentV2
struct TimelineEmptyPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ draft: this.draft, canWrite: true })
  }
}

@Preview({ title: '读取失败', colorMode: 'dark' })
@ComponentV2
struct TimelineReadFailedPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ draft: this.draft, error: 'ReadFailed' })
  }
}

@Preview({ title: '保存中与重试', colorMode: 'light' })
@ComponentV2
struct TimelineSavingPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ draft: this.draft, canWrite: true, rows: savingRows })
  }
}

@Preview({ title: '保留列表重试', colorMode: 'dark' })
@ComponentV2
struct TimelineReadOnlyPreview {
  private readonly draft: TimelineDraft = new TimelineDraft();

  build() {
    TimelineScreen({ draft: this.draft, rows: sampleRows, error: 'ReadFailed' })
  }
}

@Preview({ title: '放弃草稿', colorMode: 'light' })
@ComponentV2
struct TimelineConfirmationLightPreview {
  private readonly draft: TimelineDraft = new TimelineDraft('未发送的想法');

  build() {
    TimelineScreen({ rows: sampleRows, confirming: true, draft: this.draft })
  }
}

@Preview({ title: '切换编辑目标', colorMode: 'dark' })
@ComponentV2
struct TimelineConfirmationDarkPreview {
  private readonly draft: TimelineDraft = new TimelineDraft('正在修改的正文');

  build() {
    TimelineScreen({
      rows: sampleRows,
      confirming: true,
      editingId: sampleRows[0].id,
      draft: this.draft
    })
  }
}
