import kn from 'libkn.so';
import type {
  FlowSubscription,
  NoteTag,
  NoteTagEditorState,
  NoteTagEditorStore,
  TagItem
} from '../../../cpp/types/libkn/ffi_export';
import { parseTagError, parseViewState, type TagError, ViewState } from '../../core/generated/SharedEnums';

/** 面板独占一次编辑会话，时间线只通过数据库观察接收保存结果。 */
@ObservedV2
export class NoteTagEditorViewModel {
  /** 共享层持有选择和保存状态，输入框文本由面板管理。 */
  @Trace state: NoteTagEditorState | null = null;
  /** 候选流更新时才重新读取完整数组。 */
  @Trace available: TagItem[] = [];
  private store?: NoteTagEditorStore;
  private subscription?: FlowSubscription;

  /** 首帧前显示加载状态，后续以共享层判定为准。 */
  @Computed
  get viewState(): ViewState {
    return parseViewState(this.state?.viewState) ?? ViewState.Loading;
  }

  /** 同一快照的计数和标签区共用一次跨语言读取。 */
  @Computed
  get selected(): NoteTag[] {
    return this.state?.selectedTags ?? [];
  }

  /** 将原生枚举转换为可直接比较的本地值。 */
  @Computed
  get error(): TagError | null {
    return parseTagError(this.state?.error);
  }

  /** 编辑器挂载时按笔记 ID 创建会话，订阅持续到组件销毁。 */
  open(id: string): void {
    if (this.store) {
      return;
    }
    this.store = kn.createNoteTagEditorStore(id);
    this.subscription = kn.observeNoteTagEditor(this.store, (next: NoteTagEditorState): void => {
      if (!this.state || !next.sharesAvailableTagsWith(this.state)) {
        this.available = next.availableTags;
      }
      this.state = next;
    });
  }

  /** 在原会话恢复读取，保留已选项。 */
  retryRead(): void {
    this.store?.retryRead();
  }

  /** 按已有标签 ID 切换选择。 */
  toggleTag(id: string): void {
    this.store?.toggleTag(id);
  }

  /** 共享层接受名称（含重复）后才允许清空输入。 */
  addNewTag(name: string): boolean {
    return this.store?.addTag(name) ?? false;
  }

  /** 仅移除未入库的名称。 */
  removeNewTag(name: string): void {
    this.store?.removeNewTag(name);
  }

  /** 保存结果由快照回传。 */
  save(): void {
    this.store?.save();
  }

  /** 编辑器销毁时先退订，再释放原生会话。 */
  close(): void {
    this.subscription?.cancel();
    this.subscription = undefined;
    this.store?.close();
    this.store = undefined;
    this.state = null;
    this.available = [];
  }
}
