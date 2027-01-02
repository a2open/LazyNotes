import { AppContainer } from '../../core/state/AppContainer';
import { TagManagementActions } from './TagManagementActions';
import { TagManagementScreen } from './TagManagementScreen';
import { TagManagementViewModel } from './TagManagementViewModel';

/** 标签管理目的页，负责绑定会话生命周期与页面交互事件。 */
@ComponentV2
export struct TagManagementRoute {
  @Param container: AppContainer = AppContainer.guest();
  /** 与系统返回共用导航栈，回到个人主页。 */
  @Event onBack: () => void;
  /** 点击标签名称时预选该标签进入检索。 */
  @Event onOpenTagSearch: (id: string) => void;
  /** 目的页独占同一个会话模型。 */
  private readonly model: TagManagementViewModel = new TagManagementViewModel(this.container);
  private readonly actions: TagManagementActions = {
    onBack: () => this.onBack(),
    onSelectTag: (id: string) => this.onOpenTagSearch(id),
    onRetryRead: () => this.model.retryRead(),
    onRequestRename: (id: string) => this.model.requestRename(id),
    onUpdateRenameInput: (name: string) => this.model.updateRenameInput(name),
    onRequestDelete: (id: string) => this.model.requestDelete(id),
    onDismissDialog: () => this.model.dismissDialog(),
    onConfirmRename: () => this.model.confirmRename(),
    onConfirmDelete: () => this.model.confirmDelete()
  };

  aboutToDisappear(): void {
    this.model.close();
  }

  build() {
    NavDestination() {
      TagManagementScreen({
        tags: this.model.tags,
        viewState: this.model.viewState,
        showReadErrorBanner: this.model.state.showReadErrorBanner,
        loading: this.model.state.loading,
        readFailed: this.model.state.readFailed,
        writing: this.model.state.writing,
        canConfirm: this.model.state.canConfirm,
        error: this.model.error,
        dialogKind: this.model.dialogKind,
        renameInput: this.model.dialog?.renameInput ?? '',
        deleteTarget: this.model.dialog?.tag ?? null,
        actions: this.actions
      })
    }
    .hideTitleBar(true)
    .onShown(() => this.model.startObserving())
    .onHidden(() => this.model.stopObserving())
  }
}
