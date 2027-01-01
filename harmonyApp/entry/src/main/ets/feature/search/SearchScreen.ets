import type { SearchDay, SearchResult, TagItem } from '../../../cpp/types/libkn/ffi_export';
import { SearchPeriod, ViewState } from '../../core/generated/SharedEnums';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { ReadErrorBanner, StateEmptyView, StateLayout } from '../../ui/layout/StateLayout';
import { SearchDateFilters } from './components/SearchDateFilters';
import { SearchTagFilters } from './components/SearchTagFilters';
import { SearchResultList } from './components/SearchResultList';

/** 组合检索页，输入、清空和重试均交由会话处理。 */
@ComponentV2
export struct SearchScreen {
  /** 搜索框当前文本，默认空字符串表示不限关键词。 */
  @Param keyword: string = '';
  /** 按创建时间倒序的笔记，默认空数组，刷新时可沿用上次结果。 */
  @Param results: SearchResult[] = [];
  /** 刷新或失败时旧结果仍可滚动查看，默认禁止定位。 */
  @Param canSelectResult: boolean = false;
  /** 返回所选笔记的稳定 ID，不依赖结果顺序。 */
  @Event onSelectNote: (id: string) => void;
  /** 共享层决定的结果区状态，加载、空态和失败分别展示提示。 */
  @Require @Param viewState: ViewState;
  /** 默认隐藏。为真时在旧结果上方显示可重试提示。 */
  @Param showReadErrorBanner: boolean = false;
  /** 默认隐藏标签读取错误，失败时提供独立重试入口。 */
  @Param tagsFailed: boolean = false;
  /** 按展示顺序排列的候选标签，空数组只保留未分类入口。 */
  @Param availableTags: TagItem[] = [];
  /** 参与交集的标签 ID，空数组表示未选择具名标签。 */
  @Param selectedIds: string[] = [];
  /** 默认不限分类，选中后仅展示没有标签的笔记。 */
  @Param untagged: boolean = false;
  /** 默认全部日期，选中自定义时展开日期输入区。 */
  @Param period: SearchPeriod = SearchPeriod.All;
  /** 默认不显示校验提示，为真时根据草稿区分缺失与倒置。 */
  @Param invalidDates: boolean = false;
  /** 提交日期条件，预设不带起止日，自定义缺失的一端传空值。 */
  @Event onUpdateDateFilter: (period: SearchPeriod, start: SearchDay | null, end: SearchDay | null) => void;
  /** 按稳定 ID 切换选择，同时退出未分类。 */
  @Event onToggleTag: (id: string) => void;
  /** 切换未分类并清空具名标签选择。 */
  @Event onToggleUntagged: () => void;
  /** 顶栏返回按钮触发，交由来源页处理导航。 */
  @Event onBack: () => void;
  /** 输入变更时传递原文，清空时传空字符串。 */
  @Event onUpdateKeyword: (text: string) => void;
  /** 重置和空态清除共用，清空全部查询条件。 */
  @Event onResetFilters: () => void;
  /** 点击或读屏激活重试按钮时恢复失败的订阅。 */
  @Event onRetryRead: () => void;

  /** 重置时即使当前已是全部日期，也要通知日期区丢弃草稿。 */
  @Local private resetVersion: number = 0;

  private reset(): void {
    this.getUIContext()
      .getFocusController()
      .clearFocus();
    this.resetVersion++;
    this.onResetFilters();
  }

  @LocalBuilder
  private emptyResults() {
    Column({ space: 8 }) {
      StateEmptyView({ description: '没有找到相关笔记' })
      Button('清除条件')
        .fontSize(15)
        .height(44)
        .fontColor($r('app.color.link'))
        .backgroundColor(Color.Transparent)
        .onClick(() => this.reset())
    }
  }

  @LocalBuilder
  private resultList() {
    SearchResultList({
      results: this.results,
      canSelectResult: this.canSelectResult,
      onSelectNote: this.onSelectNote
    })
  }

  @Builder
  private filters() {
    Scroll() {
      Column({ space: 10 }) {
        Search({ value: this.keyword, placeholder: '搜索笔记内容' })
          .height(56)
          .borderRadius(8)
          .stateStyles({
            normal: {
              .borderColor($r('app.color.divider'))
              .borderWidth(0.5)
            },
            focused: {
              .borderColor($r('app.color.primary'))
              .borderWidth(2)
            }
          })
          .backgroundColor($r('app.color.field'))
          .fontColor($r('app.color.ink'))
          .placeholderColor($r('app.color.muted'))
          .onChange(this.onUpdateKeyword)
        SearchDateFilters({
          period: this.period,
          resetVersion: this.resetVersion,
          invalidDates: this.invalidDates,
          onUpdateDateFilter: this.onUpdateDateFilter
        })
        if (this.tagsFailed) {
          ReadErrorBanner({ message: '标签加载失败，点击重试', onRetry: this.onRetryRead })
        }
        SearchTagFilters({
          availableTags: this.availableTags,
          selectedIds: this.selectedIds,
          untagged: this.untagged,
          onToggleTag: this.onToggleTag,
          onToggleUntagged: this.onToggleUntagged
        })
      }
      .padding(
        {
          left: 16,
          right: 16,
          top: 12,
          bottom: 12
        })
      .width('100%')
    }
    .constraintSize({ maxHeight: '60%' })
  }

  build() {
    Column() {
      PageTopBar({ title: '查看聊天记录', onBack: this.onBack }) {
        Button('重置')
          .fontSize(15)
          .height(44)
          .fontColor($r('app.color.link'))
          .backgroundColor(Color.Transparent)
          .onClick(() => this.reset())
      }

      this.filters()
      Divider()
        .strokeWidth(0.5)
        .color($r('app.color.divider'))
      if (this.showReadErrorBanner) {
        ReadErrorBanner({ message: '搜索失败，当前显示上次结果，点击重试', onRetry: this.onRetryRead })
      }
      StateLayout({
        state: this.viewState,
        empty: this.emptyResults,
        content: this.resultList,
        onRetry: this.onRetryRead
      })
        .layoutWeight(1)
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.BOTTOM])
  }
}

const samples: SearchResult[] = [
  {
    id: '2',
    body: '周末骑车去湖边，记得带相机。',
    createdAtMs: BigInt(1767182400000),
    tags: [{ id: 'outdoor', name: '户外' }, { id: 'photo', name: '摄影' }]
  },
  {
    id: '1',
    body: '周末整理书架',
    createdAtMs: BigInt(1767096000000),
    tags: []
  }
];

const sampleTags: TagItem[] = [
  { id: 'outdoor', name: '户外', count: 2 },
  { id: 'photo', name: '摄影', count: 1 }
];

@Preview({ title: '搜索 · 浅色', colorMode: 'light' })
@ComponentV2
struct SearchLightPreview {
  build() {
    SearchScreen({
      viewState: ViewState.Success,
      keyword: '周末',
      canSelectResult: true,
      results: [samples[0]],
      availableTags: sampleTags,
      selectedIds: ['outdoor', 'photo'],
      period: SearchPeriod.LastWeek
    })
  }
}

@Preview({ title: '搜索 · 深色', colorMode: 'dark' })
@ComponentV2
struct SearchDarkPreview {
  build() {
    SearchScreen(
      {
        viewState: ViewState.Success,
        canSelectResult: true,
        results: [samples[1]],
        availableTags: sampleTags,
        untagged: true
      })
  }
}

@Preview({ title: '搜索 · 无匹配', colorMode: 'light' })
@ComponentV2
struct SearchEmptyPreview {
  build() {
    SearchScreen({ viewState: ViewState.Empty, keyword: '海边' })
  }
}

@Preview({ title: '搜索 · 读取失败', colorMode: 'dark' })
@ComponentV2
struct SearchFailurePreview {
  build() {
    SearchScreen({ viewState: ViewState.Failure, keyword: '周末' })
  }
}

@Preview({ title: '搜索 · 加载中', colorMode: 'light' })
@ComponentV2
struct SearchLoadingPreview {
  build() {
    SearchScreen({ viewState: ViewState.Loading, keyword: '周' })
  }
}

@Preview({ title: '搜索 · 读取失败后保留结果', colorMode: 'light' })
@ComponentV2
struct SearchRetryPreview {
  build() {
    SearchScreen({
      viewState: ViewState.Success,
      results: samples,
      availableTags: sampleTags,
      showReadErrorBanner: true
    })
  }
}
