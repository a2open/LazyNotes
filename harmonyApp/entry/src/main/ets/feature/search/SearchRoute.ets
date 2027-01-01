import type { SearchDay } from '../../../cpp/types/libkn/ffi_export';
import { SearchPeriod } from '../../core/generated/SharedEnums';
import { TimeZoneObserver } from '../../core/time/TimeZoneObserver';
import { SelectedNoteResult } from './SelectedNoteResult';
import { SearchScreen } from './SearchScreen';
import { SearchViewModel } from './SearchViewModel';

/** 首页、个人主页和标签管理共用的检索目的页。 */
@ComponentV2
export struct SearchRoute {
  /** 标签入口提供预选 ID，普通入口不设筛选。 */
  @Param initialTagId: string | null = null;
  @Event onBack: () => void;
  /** 仅在当前查询成功后回传选中结果，普通返回不触发。 */
  @Event onFinishToTimeline: (result: SelectedNoteResult) => void;
  private readonly model: SearchViewModel = new SearchViewModel();

  private readonly timeZoneObserver: TimeZoneObserver = new TimeZoneObserver();

  aboutToDisappear(): void {
    this.timeZoneObserver.stop();
    this.model.close();
  }

  build() {
    NavDestination() {
      SearchScreen({
        keyword: this.model.state?.keyword ?? '',
        results: this.model.results,
        canSelectResult: this.model.state?.canSelectResult ?? false,
        onSelectNote: (id: string) => {
          // 输入变化后，上一帧列表的点击可能晚于共享层的加载状态。
          if (this.model.state?.canSelectResult) {
            this.onFinishToTimeline(new SelectedNoteResult(id));
          }
        },
        viewState: this.model.viewState,
        showReadErrorBanner: this.model.state?.showReadErrorBanner ?? false,
        tagsFailed: this.model.state?.tagsFailed ?? false,
        availableTags: this.model.availableTags,
        selectedIds: this.model.selectedIds,
        untagged: this.model.state?.untagged ?? false,
        period: this.model.period,
        invalidDates: this.model.state?.invalidDates ?? false,
        onUpdateDateFilter: (period: SearchPeriod, start: SearchDay | null, end: SearchDay | null) =>
          this.model.updateDateFilter(period, start, end),
        onToggleTag: (id: string) => this.model.toggleTag(id),
        onToggleUntagged: () => this.model.toggleUntagged(),
        onBack: this.onBack,
        onUpdateKeyword: (text: string) => this.model.updateKeyword(text),
        onResetFilters: () => this.model.reset(),
        onRetryRead: () => this.model.retryRead()
      })
    }
    .hideTitleBar(true)
    .onShown(() => {
      this.model.open(this.initialTagId);
      this.timeZoneObserver.start(() => this.model.refreshTime());
    })
    .onHidden(() => {
      this.timeZoneObserver.stop();
      this.model.hide();
    })
  }
}
