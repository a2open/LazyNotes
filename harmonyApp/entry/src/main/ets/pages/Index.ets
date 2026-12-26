import kn from 'libkn.so';
import { GuestNotesModel } from './GuestNotesModel';
import { GuestNotesScreen } from './GuestNotesScreen';

@Entry
@Component
struct Index {
  @State private model: GuestNotesModel = new GuestNotesModel(kn, '');

  aboutToAppear(): void {
    const dir = this.getUIContext().getHostContext()?.filesDir ?? '';
    this.model = new GuestNotesModel(kn, dir);
    this.model.reload();
  }

  aboutToDisappear(): void {
    this.model.close();
  }

  build() {
    Column() {
      GuestNotesScreen({
        title: this.model.title,
        notes: this.model.notes,
        ready: this.model.ready,
        busy: this.model.busy,
        message: this.model.message,
        draft: this.model.draft,
        onChange: (value: string) => { this.model.draft = value; },
        onReload: () => { this.model.reload(); },
        onSave: () => { this.model.save(); }
      })
    }
  }
}
