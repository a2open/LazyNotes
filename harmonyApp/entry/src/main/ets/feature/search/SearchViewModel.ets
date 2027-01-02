import kn from 'libkn.so';
import type {
  SearchDay, SearchPeriod as NativePeriod, SearchResult, SearchState, SearchStore, TagItem
} from '../../../cpp/types/libkn/ffi_export';
import { AppContainer } from '../../core/state/AppContainer';
import { BaseViewModel } from '../../core/viewmodel/BaseViewModel';
import { parseSearchPeriod, parseViewState, SearchPeriod, ViewState } from '../../core/generated/SharedEnums';

/** AKInterop 接受原生枚举对象，界面和预览只依赖生成的枚举名。 */
function nativePeriod(period: SearchPeriod): NativePeriod {
  switch (period) {
    case SearchPeriod.Today: return kn.SearchPeriod.Today;
    case SearchPeriod.LastWeek: return kn.SearchPeriod.LastWeek;
    case SearchPeriod.LastMonth: return kn.SearchPeriod.LastMonth;
    case SearchPeriod.Custom: return kn.SearchPeriod.Custom;
    case SearchPeriod.All: return kn.SearchPeriod.All;
  }
}

function nativeDay(day: SearchDay | null): SearchDay | null {
  return day ? kn.searchDay(day.year, day.month, day.day) : null;
}

/** 页面独占搜索会话，防抖、取消旧查询和重试均由共享层负责。 */
@ObservedV2
export class SearchViewModel extends BaseViewModel {
  /** 关键词与筛选条件从共享快照回显，构造时由 Store 初值初始化。 */
  @Trace state: SearchState;
  /** 缓存跨语言数组，刷新期间保留上次成功结果。 */
  @Trace results: SearchResult[];
  /** 仅候选集合改变时重新跨语言读取。 */
  @Trace availableTags: TagItem[];
  /** 输入关键词或切换日期时复用已选标签。 */
  @Trace selectedIds: string[];
  private readonly store: SearchStore;

  /** 构造时按可选预选标签创建搜索会话。 */
  constructor(initialTagId: string | null = null, container: AppContainer = AppContainer.guest()) {
    super();
    this.store = container.createSearchStore(initialTagId);
    this.state = this.store.snapshot;
    this.results = this.state.results;
    this.availableTags = this.state.availableTags;
    this.selectedIds = this.state.selectedIds;
  }

  /** 三端共用加载、空态和失败判定，首帧前展示加载中。 */
  @Computed
  get viewState(): ViewState {
    return parseViewState(this.state.viewState) ?? ViewState.Loading;
  }

  /** 非法草稿仍展开自定义区，实际查询沿用上一次有效日期。 */
  @Computed
  get period(): SearchPeriod {
    return this.state.invalidDates ? SearchPeriod.Custom :
      parseSearchPeriod(this.state.dates.period) ?? SearchPeriod.All;
  }

  protected observe(): void {
    this.collect(kn.observeSearch(this.store, (next: SearchState): void => {
      if (!next.sharesResultsWith(this.state)) {
        this.results = next.results;
      }
      if (!next.sharesTagsWith(this.state)) {
        this.availableTags = next.availableTags;
      }
      if (!next.sharesSelectionWith(this.state)) {
        this.selectedIds = next.selectedIds;
      }
      this.state = next;
    }));
  }

  /** 页面显示或恢复时按当前本地日历校准日期筛选。 */
  refreshTime(): void {
    this.store.refreshTime();
  }

  /** 原样转交输入，清空时立即查询全部笔记。 */
  updateKeyword(keyword: string): void {
    this.store.updateKeyword(keyword);
  }

  /** 提交本地公历分量，区间校验与日界换算由共享层完成。 */
  updateDateFilter(period: SearchPeriod, start: SearchDay | null, end: SearchDay | null): void {
    this.store.setDates(nativePeriod(period), nativeDay(start), nativeDay(end));
  }

  /** 按稳定 ID 切换交集条件。 */
  toggleTag(id: string): void {
    this.store.toggleTag(id);
  }

  /** 未分类与标签互斥。 */
  toggleUntagged(): void {
    this.store.toggleUntagged();
  }

  /** 清除关键词和所有筛选条件。 */
  reset(): void {
    this.store.reset();
  }

  /** 保留当前条件，恢复失败的订阅。 */
  retryRead(): void {
    this.store.retryRead();
  }

  /** 出栈时同时取消待执行的查询。 */
  close(): void {
    this.stopObserving();
    this.store.close();
    this.results = [];
    this.availableTags = [];
    this.selectedIds = [];
  }
}
