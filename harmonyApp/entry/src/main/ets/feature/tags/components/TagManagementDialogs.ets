import type { TagItem } from '../../../../cpp/types/libkn/ffi_export';
import { TagError } from '../../../core/generated/SharedEnums';
import { AppDialogCard } from '../../../ui/component/AppDialogs';
import { ReadErrorBanner } from '../../../ui/layout/StateLayout';

/** 重命名冲突或写入失败时保留输入草稿。 */
@ComponentV2
export struct TagRenameDialogCard {
  @Require @Param renameInput: string;
  /** 最近一次重命名失败原因；为 null 或非重命名错误时隐藏提示。 */
  @Param error: TagError | null = null;
  /** 保存期间锁定输入和取消操作。 */
  @Param writing: boolean = false;
  /** 确认按钮和键盘完成键共用此提交条件。 */
  @Param canConfirm: boolean = false;
  /** 订阅中断时在弹窗顶部显示重试横幅。 */
  @Param readFailed: boolean = false;
  /** 重新读取时禁用重试横幅。 */
  @Param loading: boolean = false;
  @Event onUpdateRenameInput: (name: string) => void;
  @Event onDismiss: () => void;
  @Event onConfirm: () => void;
  /** 在保留当前输入草稿的前提下重新订阅标签。 */
  @Event onRetryRead: () => void;

  @Computed
  get errorText(): string {
    switch (this.error) {
      case TagError.NameConflict:
        return '已存在同名标签，请换一个名称';
      case TagError.InvalidName:
        return '标签不能为空，也不能含空白、不可见字符或「#，。！？、,!?」';
      case TagError.WriteFailed:
        return '保存失败，请重试';
      default:
        return '';
    }
  }

  build() {
    AppDialogCard({
      title: '重命名标签',
      confirmText: '保存',
      confirmColor: $r('app.color.link'),
      canDismiss: !this.writing,
      canConfirm: this.canConfirm,
      onDismiss: this.onDismiss,
      onConfirm: this.onConfirm
    }) {
      Column({ space: 8 }) {
        if (this.readFailed) {
          ReadErrorBanner({ loading: this.loading, onRetry: this.onRetryRead })
        }
        TextInput({ text: this.renameInput, placeholder: '请输入新标签名' })
          .fontSize(16)
          .fontColor($r('app.color.ink'))
          .placeholderColor($r('app.color.muted'))
          .backgroundColor($r('app.color.field'))
          .borderRadius(8)
          .height(46)
          .id('tagRenameInput')
          .defaultFocus(true)
          .enabled(!this.writing)
          .onChange(this.onUpdateRenameInput)
          .enterKeyType(EnterKeyType.Done)
          .onSubmit(() => {
            if (this.canConfirm) {
              this.onConfirm();
            }
          })
        if (this.errorText) {
          Text(this.errorText)
            .fontSize(13)
            .fontColor($r('app.color.error'))
        }
      }
      .width('100%')
      .alignItems(HorizontalAlign.Start)
    }
  }
}

/** 删除确认使用固定快照，避免列表刷新改变用户待确认的范围。 */
@ComponentV2
export struct TagDeleteDialogCard {
  /** 待删除的标签及打开弹窗时确认的关联数量。 */
  @Require @Param tag: TagItem;
  /** 最近一次删除失败原因；关联数量变化时提示按最新计数再次确认。 */
  @Param error: TagError | null = null;
  /** 删除期间禁止取消。 */
  @Param writing: boolean = false;
  @Param canConfirm: boolean = false;
  /** 订阅中断时在弹窗顶部显示重试横幅。 */
  @Param readFailed: boolean = false;
  /** 重新读取时禁用重试横幅。 */
  @Param loading: boolean = false;
  @Event onDismiss: () => void;
  /** 按当前弹窗展示的关联数量确认删除。 */
  @Event onConfirm: () => void;
  @Event onRetryRead: () => void;

  @Computed
  get errorText(): string {
    switch (this.error) {
      case TagError.CountChanged:
        return `关联笔记数已更新为 ${this.tag.count} 条，请再次确认删除。`;
      case TagError.WriteFailed:
        return '删除失败，请重试';
      default:
        return '';
    }
  }

  build() {
    AppDialogCard({
      title: '删除标签',
      confirmText: '删除',
      confirmColor: $r('app.color.error'),
      canDismiss: !this.writing,
      canConfirm: this.canConfirm,
      onDismiss: this.onDismiss,
      onConfirm: this.onConfirm
    }) {
      Column({ space: 8 }) {
        if (this.readFailed) {
          ReadErrorBanner({ loading: this.loading, onRetry: this.onRetryRead })
        }
        Text(`移除 #${this.tag.name}？将从 ${this.tag.count} 条笔记中移除该标签，所有关联笔记的正文均会保留。`)
          .fontSize(14)
          .lineHeight(20)
          .fontColor($r('app.color.ink'))
        if (this.errorText) {
          Text(this.errorText)
            .fontSize(13)
            .fontColor($r('app.color.error'))
        }
      }
      .width('100%')
      .alignItems(HorizontalAlign.Start)
    }
  }
}

const previewWorkTag: TagItem = { id: 'tag-1', name: '工作', count: 2 };

@Preview({ title: '重名冲突 · 浅色', colorMode: 'light' })
@ComponentV2
struct TagRenameConflictPreview {
  build() {
    TagRenameDialogCard({ renameInput: '灵感', error: TagError.NameConflict, canConfirm: true })
  }
}

@Preview({ title: '保留输入重试 · 深色窄屏', colorMode: 'dark', width: 300 })
@ComponentV2
struct TagRenameRetryPreview {
  build() {
    TagRenameDialogCard({ renameInput: '灵感', readFailed: true })
  }
}

@Preview({ title: '删除确认 · 深色', colorMode: 'dark' })
@ComponentV2
struct TagDeletePreview {
  build() {
    TagDeleteDialogCard({ tag: previewWorkTag, canConfirm: true })
  }
}

@Preview({ title: '数量变化 · 浅色', colorMode: 'light' })
@ComponentV2
struct TagDeleteCountChangedPreview {
  build() {
    TagDeleteDialogCard({ tag: previewWorkTag, error: TagError.CountChanged, canConfirm: true })
  }
}
