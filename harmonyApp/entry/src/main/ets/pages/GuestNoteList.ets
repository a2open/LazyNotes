import { GuestNote } from './GuestNotesModel';

/** 显示共享仓储返回的原始顺序与完整 ID，便于重启后逐条比对。 */
@Component
export struct GuestNoteList {
  @Prop notes: GuestNote[] = [];
  @Prop ready: boolean = false;
  @Prop busy: boolean = false;

  build() {
    Stack() {
      if (this.notes.length > 0) {
        List({ space: 18 }) {
          ForEach(this.notes, (note: GuestNote) => {
            ListItem() {
              Column({ space: 6 }) {
                Text(note.body)
                  .fontSize(17).fontColor('#111111').backgroundColor($r('app.color.bubble'))
                  .padding(12).borderRadius(12).copyOption(CopyOptions.InApp)
                Text(note.id).fontSize(12).fontColor($r('app.color.muted')).copyOption(CopyOptions.InApp)
              }
              .alignItems(HorizontalAlign.End).width('100%')
            }
          }, (note: GuestNote) => note.id)
        }
        .width('100%').height('100%')
      } else if (this.busy) {
        LoadingProgress().width(32).height(32)
      } else if (this.ready) {
        Text('还没有笔记').fontSize(16).fontColor($r('app.color.muted'))
      }
    }
    .width('100%').height('100%').padding(16).backgroundColor($r('app.color.background'))
  }
}
