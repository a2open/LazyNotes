import type { TagItem } from '../../../../cpp/types/libkn/ffi_export';
import { TagError } from '../../../core/generated/SharedEnums';
import { AppDialogCard } from '../../../ui/component/AppDialogs';
import { ReadErrorBanner } from '../../../ui/layout/StateLayout';

/**
 * 重命名标签弹窗卡片。
 * 脱离原生窗口宿主独立渲染，校验冲突或写入失败时保留当前输入草稿。
 */
@ComponentV2
export struct TagRenameDialogCard {
  /** 当前重命名输入草稿。 */
  @Require @Param renameInput: string;
  /** 最近一次重命名失败原因；为 null 或非重命名错误时隐藏提示。 */
  @Param error: TagError | null = null;
  /** 正在提交保存；为 true 时锁定输入框与取消按钮。 */
  @Param writing: boolean = false;
  /** 是否允许提交保存，按钮点击与键盘完成键共用。 */
  @Param canConfirm: boolean = false;
  /** 标签订阅中断；为 true 时在弹窗顶部显示读取重试横幅。 */
  @Param readFailed: boolean = false;
  /** 正在重新读取标签；为 true 时禁用重试横幅。 */
  @Param loading: boolean = false;
  /** 原样上报输入框变更文本。 */
  @Event onUpdateRenameInput: (name: string) => void;
  /** 请求取消重命名操作。 */
  @Event onDismiss: () => void;
  /** 提交当前草稿进行校验与保存。 */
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

/**
 * 删除标签确认弹窗卡片。
 * 始终使用弹窗快照固定的标签与关联数量，防止后台列表刷新静默篡改待确认范围。
 */
@ComponentV2
export struct TagDeleteDialogCard {
  /** 待确认删除的目标标签快照（含固定的关联笔记数）。 */
  @Require @Param tag: TagItem;
  /** 最近一次删除失败原因；关联数量变化时提示按最新计数再次确认。 */
  @Param error: TagError | null = null;
  /** 正在执行删除；为 true 时锁定取消按钮。 */
  @Param writing: boolean = false;
  /** 是否允许确认删除。 */
  @Param canConfirm: boolean = false;
  /** 标签订阅中断；为 true 时在弹窗顶部显示读取重试横幅。 */
  @Param readFailed: boolean = false;
  /** 正在重新读取标签；为 true 时禁用重试横幅。 */
  @Param loading: boolean = false;
  /** 请求取消删除确认弹窗。 */
  @Event onDismiss: () => void;
  /** 按当前弹窗展示的关联数量确认删除。 */
  @Event onConfirm: () => void;
  /** 重新订阅标签列表。 */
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
