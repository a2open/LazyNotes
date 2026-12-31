import { hilog } from '@kit.PerformanceAnalysisKit';
import type { TagItem } from '../../../cpp/types/libkn/ffi_export';
import { TagDialogKind, TagError, ViewState } from '../../core/generated/SharedEnums';
import { AppDialogHost } from '../../ui/component/AppDialogs';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { ReadErrorBanner, StateEmptyView, StateLayout } from '../../ui/layout/StateLayout';
import { TagDeleteDialogCard, TagRenameDialogCard } from './components/TagManagementDialogs';
import { TagManagementActions } from './TagManagementActions';

/** 标签管理展示页面：统一承载标签列表、缺失提示与重命名/删除原生弹窗。 */
@ComponentV2
export struct TagManagementScreen {
  /** 共享层排好序的标签与笔记数。 */
  @Param tags: TagItem[] = [];
  /** 加载、失败、空态和列表由共享层区分。 */
  @Require @Param viewState: ViewState;
  /** 已有标签时读取中断，在列表上方提供重试。 */
  @Param showReadErrorBanner: boolean = false;
  /** 读取中禁用重试操作。 */
  @Param loading: boolean = false;
  /** 标签订阅中断状态，透传给已打开的弹窗展示重试横幅。 */
  @Param readFailed: boolean = false;
  /** 改名或删除提交中，锁定弹窗输入与取消操作。 */
  @Param writing: boolean = false;
  /** 共享层判定当前弹窗能否提交确认。 */
  @Param canConfirm: boolean = false;
  /** 最近一次改名或删除错误；目标已不存在时在列表页提示，其余错误在弹窗内提示。 */
  @Param error: TagError | null = null;
  /** 当前打开的弹窗类型；为 null 时关闭原生弹窗。 */
  @Param dialogKind: TagDialogKind | null = null;
  /** 重命名弹窗的当前输入草稿。 */
  @Param renameInput: string = '';
  /** 删除确认弹窗固定的目标标签快照。 */
  @Param deleteTarget: TagItem | null = null;
  /** 页面入口绑定的用户交互回调，预览默认无副作用。 */
  @Param actions: TagManagementActions = new TagManagementActions();

  private readonly dialogHost: AppDialogHost = new AppDialogHost();

  @Monitor('error')
  onErrorChange(): void {
    if (this.error !== TagError.MissingTag) {
      return;
    }
    try {
      this.getUIContext()
        .getPromptAction()
        .showToast({ message: '标签已不存在' });
    } catch {
      hilog.warn(0, 'LazyNotes', '无法显示标签已不存在的提示');
    }
  }

  @Monitor('dialogKind', 'deleteTarget')
  syncDialog(): void {
    if (this.dialogKind === null || (this.dialogKind === TagDialogKind.Delete && this.deleteTarget === null)) {
      this.dialogHost.close();
      return;
    }
    this.dialogHost.open(
      this.getUIContext(),
      () => {
        this.tagDialogContent();
      },
      this.actions.onDismissDialog,
      () => !this.writing
    );
  }

  aboutToDisappear(): void {
    this.dialogHost.close();
  }

  @Builder
  private tagDialogContent() {
    if (this.dialogKind === TagDialogKind.Rename) {
      TagRenameDialogCard({
        renameInput: this.renameInput,
        error: this.error,
        writing: this.writing,
        canConfirm: this.canConfirm,
        readFailed: this.readFailed,
        loading: this.loading,
        onUpdateRenameInput: this.actions.onUpdateRenameInput,
        onDismiss: this.actions.onDismissDialog,
        onConfirm: this.actions.onConfirmRename,
        onRetryRead: this.actions.onRetryRead
      })
    } else if (this.dialogKind === TagDialogKind.Delete && this.deleteTarget) {
      TagDeleteDialogCard({
        tag: this.deleteTarget,
        error: this.error,
        writing: this.writing,
        canConfirm: this.canConfirm,
        readFailed: this.readFailed,
        loading: this.loading,
        onDismiss: this.actions.onDismissDialog,
        onConfirm: this.actions.onConfirmDelete,
        onRetryRead: this.actions.onRetryRead
      })
    }
  }

  @LocalBuilder
  private emptyTags() {
    StateEmptyView({ title: '暂无标签', description: '发送时输入 #标签 即可创建' })
  }

  @LocalBuilder
  private tagManagementList() {
    TagManagementList({
      tags: this.tags,
      onSelectTag: this.actions.onSelectTag,
      onRequestRename: this.actions.onRequestRename,
      onRequestDelete: this.actions.onRequestDelete
    })
  }

  build() {
    Column() {
      PageTopBar({ title: '标签管理', onBack: this.actions.onBack })
      if (this.showReadErrorBanner) {
        ReadErrorBanner({ loading: this.loading, onRetry: this.actions.onRetryRead })
      }
      StateLayout({
        state: this.viewState,
        onRetry: this.actions.onRetryRead,
        empty: this.emptyTags,
        content: this.tagManagementList
      })
        .layoutWeight(1)
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.BOTTOM])
    .onAppear(() => this.syncDialog())
  }
}

@ComponentV2
struct TagManagementList {
  @Require @Param tags: TagItem[];
  /** 点击标签名称或读屏激活时，按稳定 ID 打开搜索。 */
  @Event onSelectTag: (id: string) => void;
  @Event onRequestRename: (id: string) => void;
  @Event onRequestDelete: (id: string) => void;

  build() {
    List() {
      Repeat<TagItem>(this.tags)
        .each((item: RepeatItem<TagItem>) => {
          ListItem() {
            TagManagementRow({
              tag: item.item,
              onSelectTag: this.onSelectTag,
              onRequestRename: this.onRequestRename,
              onRequestDelete: this.onRequestDelete
            })
          }
        })
        .key((tag: TagItem): string => tag.id)
        .virtualScroll()
    }
    .width('100%')
    .height('100%')
    .contentStartOffset(12)
    .contentEndOffset(12)
    .divider({ strokeWidth: 0.5, color: $r('app.color.divider'), startMargin: 16 })
  }
}

@ComponentV2
struct TagManagementRow {
  @Require @Param tag: TagItem;
  /** 点击标签名称或读屏激活时，按稳定 ID 打开搜索。 */
  @Event onSelectTag: (id: string) => void;
  @Event onRequestRename: (id: string) => void;
  @Event onRequestDelete: (id: string) => void;

  build() {
    Row() {
      Column({ space: 3 }) {
        Text(`#${this.tag.name}`)
          .fontSize(16)
          .fontColor($r('app.color.ink'))
        Text(`${this.tag.count} 条笔记`)
          .fontSize(13)
          .fontColor($r('app.color.muted'))
      }
      .alignItems(HorizontalAlign.Start)
      .layoutWeight(1)
      .padding({ top: 5, bottom: 5 })
      .accessibilityGroup(true)
      .onClick(() => this.onSelectTag(this.tag.id))

      Button('重命名')
        .height(44)
        .padding({ left: 10, right: 10 })
        .fontSize(14)
        .fontColor($r('app.color.link'))
        .backgroundColor(Color.Transparent)
        .accessibilityText(`重命名标签${this.tag.name}`)
        .onClick(() => this.onRequestRename(this.tag.id))
      Button('删除')
        .height(44)
        .padding({ left: 10, right: 10 })
        .fontSize(14)
        .fontColor($r('app.color.error'))
        .backgroundColor(Color.Transparent)
        .accessibilityText(`删除标签${this.tag.name}`)
        .onClick(() => this.onRequestDelete(this.tag.id))
    }
    .width('100%')
    .padding(
      {
        left: 16,
        right: 6,
        top: 8,
        bottom: 8
      })
    .backgroundColor($r('app.color.surface'))
  }
}

// 与共享层 TagPreviewFixtures 使用相同的虚构标签，预览不加载原生会话。
const previewTags: TagItem[] = [
  { id: 'tag-1', name: '工作', count: 6 },
  { id: 'tag-2', name: '灵感', count: 3 },
  { id: 'tag-3', name: '户外骑行与周末探索路线规划超长标签', count: 2 },
  { id: 'tag-4', name: '咖啡', count: 1 }
];

@Preview({ title: '标签管理 · 浅色', colorMode: 'light' })
@ComponentV2
struct TagManagementLightPreview {
  build() {
    TagManagementScreen({ viewState: ViewState.Success, tags: previewTags })
  }
}

@Preview({ title: '标签管理 · 深色窄屏', colorMode: 'dark', width: 300 })
@ComponentV2
struct TagManagementDarkPreview {
  build() {
    TagManagementScreen({ viewState: ViewState.Success, tags: previewTags })
  }
}

@Preview({ title: '标签加载中', colorMode: 'light' })
@ComponentV2
struct TagManagementLoadingPreview {
  build() {
    TagManagementScreen({ viewState: ViewState.Loading, loading: true })
  }
}

@Preview({ title: '暂无标签', colorMode: 'light' })
@ComponentV2
struct TagManagementEmptyPreview {
  build() {
    TagManagementScreen({ viewState: ViewState.Empty })
  }
}

@Preview({ title: '标签读取失败', colorMode: 'dark' })
@ComponentV2
struct TagManagementFailurePreview {
  build() {
    TagManagementScreen({ viewState: ViewState.Failure })
  }
}

@Preview({ title: '保留标签重试', colorMode: 'light' })
@ComponentV2
struct TagManagementBannerPreview {
  build() {
    TagManagementScreen({ viewState: ViewState.Success, tags: previewTags, showReadErrorBanner: true })
  }
}
