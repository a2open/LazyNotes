/** 检索页返回时间线的定位结果，只携带已保存笔记的稳定 ID。 */
export class SelectedNoteResult {
  readonly noteId: string;

  constructor(noteId: string) {
    this.noteId = noteId;
  }
}
