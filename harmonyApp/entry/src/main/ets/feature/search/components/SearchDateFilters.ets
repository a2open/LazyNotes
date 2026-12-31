import type { SearchDay } from '../../../../cpp/types/libkn/ffi_export';
import { SearchPeriod } from '../../../core/generated/SharedEnums';
import { SearchFilterChip } from './SearchFilterChip';

/** 日期预设按本地日历计算，草稿随预设切换保留，仅在重置时清空。 */
@ComponentV2
export struct SearchDateFilters {
  /** 高亮的日期预设，自定义草稿无效时仍显示自定义。 */
  @Require @Param period: SearchPeriod;
  /** 默认不显示校验提示，为真时根据草稿区分缺失与倒置。 */
  @Param invalidDates: boolean = false;
  /** 提交日期条件，预设不带起止日，自定义缺失的一端传空值。 */
  @Event onUpdateDateFilter: (period: SearchPeriod, start: SearchDay | null, end: SearchDay | null) => void;

  /** 默认从零开始，每次变化清除保留的自定义日期草稿。 */
  @Param resetVersion: number = 0;
  @Local private start: SearchDay | null = null;
  @Local private end: SearchDay | null = null;

  @Monitor('resetVersion')
  private clearDraft(): void {
    this.start = null;
    this.end = null;
  }

  @Builder
  private preset(label: string, period: SearchPeriod) {
    SearchFilterChip({
      label,
      selected: this.period === period,
      onSelect: () => {
        this.getUIContext()
          .getFocusController()
          .clearFocus();
        if (period !== this.period) {
          const custom = period === SearchPeriod.Custom;
          this.onUpdateDateFilter(period, custom ? this.start : null, custom ? this.end : null);
        }
      }
    })
  }

  build() {
    Column({ space: 10 }) {
      Scroll() {
        Row({ space: 8 }) {
          this.preset('全部日期', SearchPeriod.All)
          this.preset('今天', SearchPeriod.Today)
          this.preset('近 7 天', SearchPeriod.LastWeek)
          this.preset('近 30 天', SearchPeriod.LastMonth)
          this.preset('自定义', SearchPeriod.Custom)
        }
      }
      .width('100%')
      .align(Alignment.Start)
      .scrollable(ScrollDirection.Horizontal)
      .scrollBar(BarState.Off)

      if (this.period === SearchPeriod.Custom) {
        CustomDateRange({
          start: this.start,
          end: this.end,
          invalidDates: this.invalidDates,
          onChangeRange: (start: SearchDay | null, end: SearchDay | null) => {
            this.start = start;
            this.end = end;
            this.onUpdateDateFilter(SearchPeriod.Custom, start, end);
          }
        })
      }
    }
    .alignItems(HorizontalAlign.Start)
  }
}

/** 草稿保留年月日，避免切换时区使已选日期偏移。只有确定才提交。 */
@ComponentV2
struct CustomDateRange {
  /** 默认不显示校验提示，为真时根据草稿区分缺失与倒置。 */
  @Param invalidDates: boolean = false;
  /** 日期选择器确认后提交草稿，未选的一端传空值。 */
  @Event onChangeRange: (start: SearchDay | null, end: SearchDay | null) => void;
  /** 起日草稿，默认空值显示开始日期占位。 */
  @Param start: SearchDay | null = null;
  /** 止日草稿，默认空值显示结束日期占位。 */
  @Param end: SearchDay | null = null;

  private pick(isStart: boolean): void {
    this.getUIContext()
      .getFocusController()
      .clearFocus();
    const day = isStart ? this.start : this.end;
    this.getUIContext()
      .showDatePickerDialog({
        selected: day ? new Date(day.year, day.month - 1, day.day) : new Date(),
        onDateAccept: (date: Date) => {
          const value: SearchDay = { year: date.getFullYear(), month: date.getMonth() + 1, day: date.getDate() };
          this.onChangeRange(isStart ? value : this.start, isStart ? this.end : value);
        }
      });
  }

  private dateLabel(isStart: boolean): string {
    const day = isStart ? this.start : this.end;
    if (!day) {
      return isStart ? '开始日期' : '结束日期';
    }
    const month = day.month.toString()
      .padStart(2, '0');
    return `${day.year}-${month}-${day.day.toString()
      .padStart(2, '0')}`;
  }

  @Builder
  private dateButton(isStart: boolean) {
    Button(this.dateLabel(isStart), { type: ButtonType.Normal })
      .layoutWeight(1)
      .height(40)
      .borderWidth(0.5)
      .borderColor($r('app.color.divider'))
      .borderRadius(8)
      .fontSize(14)
      .fontColor((isStart ? this.start : this.end) ? $r('app.color.ink') : $r('app.color.muted'))
      .backgroundColor($r('app.color.field'))
      .onClick(() => this.pick(isStart))
  }

  build() {
    Column({ space: 6 }) {
      Row({ space: 8 }) {
        this.dateButton(true)
        Text('至')
          .fontSize(14)
          .fontColor($r('app.color.muted'))
        this.dateButton(false)
      }
      .width('100%')

      if (this.invalidDates) {
        Text(!this.start || !this.end ? '请选择完整的开始和结束日期' : '开始日期不能晚于结束日期')
          .fontSize(13)
          .fontColor($r('app.color.error'))
      }
    }
    .alignItems(HorizontalAlign.Start)
  }
}

@Preview({ title: '自定义日期 · 未填全', colorMode: 'dark' })
@ComponentV2
struct CustomDatePreview {
  build() {
    SearchDateFilters({ period: SearchPeriod.Custom, invalidDates: true })
      .padding(16)
      .backgroundColor($r('app.color.background'))
  }
}
