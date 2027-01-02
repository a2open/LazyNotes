import kn from 'libkn.so';
import type {
  NoteTag,
  NoteTagEditorState,
  NoteTagEditorStore,
  TagItem
} from '../../../cpp/types/libkn/ffi_export';
import { AppContainer } from '../../core/state/AppContainer';
import { BaseViewModel } from '../../core/viewmodel/BaseViewModel';
import { parseTagError, parseViewState, type TagError, ViewState } from '../../core/generated/SharedEnums';

/** 面板独占一次编辑会话，时间线只通过数据库观察接收保存结果。 */
@ObservedV2
export class NoteTagEditorViewModel extends BaseViewModel {
  /** 共享层持有选择和保存状态，构造时由 Store 初值初始化。 */
  @Trace state: NoteTagEditorState;
  /** 候选流更新时才重新读取完整数组。 */
  @Trace available: TagItem[];
  private readonly store: NoteTagEditorStore;

  /** 构造时按目标笔记 ID 创建编辑会话。 */
  constructor(noteId: string, container: AppContainer = AppContainer.guest()) {
    super();
    this.store = container.createNoteTagEditorStore(noteId);
    this.state = this.store.snapshot;
    this.available = this.state.availableTags;
  }

  /** 首帧前显示加载状态，后续以共享层判定为准。 */
  @Computed
  get viewState(): ViewState {
    return parseViewState(this.state.viewState) ?? ViewState.Loading;
  }

  /** 同一快照的计数和标签区共用一次跨语言读取。 */
  @Computed
  get selected(): NoteTag[] {
    return this.state.selectedTags;
  }

  /** 将原生枚举转换为可直接比较的本地值。 */
  @Computed
  get error(): TagError | null {
    return parseTagError(this.state.error);
  }

  protected observe(): void {
    this.collect(kn.observeNoteTagEditor(this.store, (next: NoteTagEditorState): void => {
      if (!next.sharesAvailableTagsWith(this.state)) {
        this.available = next.availableTags;
      }
      this.state = next;
    }));
  }

  /** 在原会话恢复读取，保留已选项。 */
  retryRead(): void {
    this.store.retryRead();
  }

  /** 按已有标签 ID 切换选择。 */
  toggleTag(id: string): void {
    this.store.toggleTag(id);
  }

  /** 共享层接受名称（含重复）后才允许清空输入。 */
  addNewTag(name: string): boolean {
    return this.store.addTag(name);
  }

  /** 仅移除未入库的名称。 */
  removeNewTag(name: string): void {
    this.store.removeNewTag(name);
  }

  /** 保存结果由快照回传。 */
  save(): void {
    this.store.save();
  }

  /** 编辑器销毁时先退订，再释放原生会话。 */
  close(): void {
    this.stopObserving();
    this.store.close();
    this.available = [];
  }
}
