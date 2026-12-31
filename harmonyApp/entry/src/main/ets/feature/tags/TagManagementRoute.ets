import { TagManagementScreen } from './TagManagementScreen';
import { TagManagementViewModel } from './TagManagementViewModel';

/** 标签管理目的页，订阅随页面可见性启停。 */
@ComponentV2
export struct TagManagementRoute {
  /** 与系统返回共用导航栈，回到个人主页。 */
  @Event onBack: () => void;
  private readonly model: TagManagementViewModel = new TagManagementViewModel();

  aboutToDisappear(): void {
    this.model.close();
  }

  build() {
    NavDestination() {
      TagManagementScreen({
        tags: this.model.tags,
        viewState: this.model.viewState,
        showReadErrorBanner: this.model.state?.showReadErrorBanner ?? false,
        loading: this.model.state?.loading ?? true,
        onBack: this.onBack,
        onRetryRead: () => this.model.retryRead()
      })
    }
    .hideTitleBar(true)
    .onShown(() => this.model.open())
    .onHidden(() => this.model.hide())
  }
}
