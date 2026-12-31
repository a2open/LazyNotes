import type { TagItem } from '../../../cpp/types/libkn/ffi_export';
import { ViewState } from '../../core/generated/SharedEnums';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { ReadErrorBanner, StateEmptyView, StateLayout } from '../../ui/layout/StateLayout';

/** 标签管理只展示已保存的关联，重试期间保留上一次成功读取的列表。 */
@ComponentV2
export struct TagManagementScreen {
  /** 共享层排好序的标签与笔记数。 */
  @Param tags: TagItem[] = [];
  /** 加载、失败、空态和列表由共享层区分。 */
  @Require @Param viewState: ViewState;
  /** 已有标签时读取中断，在列表上方提供重试。 */
  @Param showReadErrorBanner: boolean = false;
  /** 重试期间禁用横幅。 */
  @Param loading: boolean = false;
  /** 返回个人主页。 */
  @Event onBack: () => void;
  /** 重新订阅标签。 */
  @Event onRetryRead: () => void;

  @LocalBuilder
  private emptyTags() {
    StateEmptyView({ title: '暂无标签', description: '发送时输入 #标签 即可创建' })
  }

  @LocalBuilder
  private tagManagementList() {
    TagManagementList({ tags: this.tags })
  }

  build() {
    Column() {
      PageTopBar({ title: '标签管理', onBack: this.onBack })
      if (this.showReadErrorBanner) {
        ReadErrorBanner({ loading: this.loading, onRetry: this.onRetryRead })
      }
      StateLayout({
        state: this.viewState,
        onRetry: this.onRetryRead,
        empty: this.emptyTags,
        content: this.tagManagementList
      })
        .layoutWeight(1)
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.BOTTOM])
  }
}

@ComponentV2
struct TagManagementList {
  @Require @Param tags: TagItem[];

  build() {
    List() {
      Repeat<TagItem>(this.tags)
        .each((item: RepeatItem<TagItem>) => {
          ListItem() {
            TagManagementRow({ tag: item.item })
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

  build() {
    Column({ space: 3 }) {
      Text(`#${this.tag.name}`)
        .fontSize(16)
        .fontColor($r('app.color.ink'))
      Text(`${this.tag.count} 条笔记`)
        .fontSize(13)
        .fontColor($r('app.color.muted'))
    }
    .alignItems(HorizontalAlign.Start)
    .width('100%')
    .padding({ left: 16, right: 16, top: 13, bottom: 13 })
    .backgroundColor($r('app.color.surface'))
    .accessibilityGroup(true)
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
