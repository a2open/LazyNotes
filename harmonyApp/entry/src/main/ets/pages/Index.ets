import { AccountExitRoute } from '../feature/profile/AccountExitRoute';
import { AppNavigation } from '../navigation/AppNavigation';
import { IndexViewModel } from './IndexViewModel';

@Entry
@ComponentV2
struct Index {
  private readonly model: IndexViewModel = new IndexViewModel();

  aboutToAppear(): void {
    this.model.open();
  }

  aboutToDisappear(): void {
    this.model.close();
  }

  build() {
    Stack() {
      if (this.model.session) {
        AppNavigation({
          sessionKey: this.model.session.sessionKey,
          canOpenAuth: () => this.model.canOpenAuth()
        })
      }
      // 切回游客会清空导航栈，清理失败时仍需保留退出与注销弹窗以支持重试。
      AccountExitRoute()
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
  }
}
