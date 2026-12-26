import { GuestNote } from './GuestNotesModel';
import { GuestNoteList } from './GuestNoteList';
import { TimelineComposer } from './TimelineComposer';

/** 鸿蒙本地读写验证页。预览只使用虚构快照，不加载动态库。 */
@Component
export struct GuestNotesScreen {
  @Prop title: string = '';
  @Prop notes: GuestNote[] = [];
  @Prop ready: boolean = false;
  @Prop busy: boolean = false;
  @Prop message: string = '';
  @Prop draft: string = '';
  onChange: (value: string) => void = () => {};
  onSave: () => void = () => {};
  onReload: () => void = () => {};

  build() {
    Column() {
      Row() {
        Text(this.title).fontSize(22).fontWeight(FontWeight.Bold).fontColor($r('app.color.ink'))
        Blank()
        Button('重新读取', { type: ButtonType.Normal })
          .backgroundColor(Color.Transparent).fontColor($r('app.color.link'))
          .enabled(!this.busy).onClick(this.onReload)
      }
      .width('100%').padding({ left: 20, right: 4 }).height(60)

      GuestNoteList({ notes: this.notes, ready: this.ready, busy: this.busy })
        .layoutWeight(1)

      if (this.message.length > 0) {
        Text(this.message).width('100%').fontSize(14).fontColor($r('app.color.error'))
          .padding({ top: 10, left: 16, right: 16, bottom: 10 })
      }
      TimelineComposer({
        draft: this.draft, canSave: this.ready && !this.busy,
        onChange: this.onChange, onSave: this.onSave
      })
    }
    .width('100%').height('100%').backgroundColor($r('app.color.surface'))
  }
}

@Preview({ title: 'Light', colorMode: 'light' })
@Component
struct GuestNotesLightPreview {
  build() {
    GuestNotesScreen({
      title: '懒人笔记', ready: true, draft: '沿着湖边走一圈',
      notes: [{ id: 'demo-1', body: '周末骑车去湖边，记得带上相机。' },
        { id: 'demo-2', body: '明早七点出发\n带上水和早餐 🚲' }]
    })
  }
}

@Preview({ title: 'DarkRetry', colorMode: 'dark' })
@Component
struct GuestNotesDarkPreview {
  build() {
    GuestNotesScreen({ title: '懒人笔记', message: '读取失败，请重新读取', draft: '保留的输入' })
  }
}
