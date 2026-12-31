const BACK_BUTTON_SIZE = 44;

/** 页面共用顶栏，标题相对页面居中，背景延伸到状态栏。 */
@ComponentV2
export struct PageTopBar {
  /** 必填的页面标题，过长时单行省略，读屏保留全文。 */
  @Require @Param title: string;
  /** 未传时隐藏左侧按钮。点击按钮或通过读屏激活「返回」时触发。 */
  @Param onBack: (() => void) | undefined = undefined;
  /** 右侧操作区随内容横向展开，默认留空。调用方为操作按钮提供无障碍名称。 */
  @BuilderParam trailing?: () => void;

  @Builder
  private backButton() {
    if (this.onBack) {
      Button({ type: ButtonType.Normal }) {
        SymbolGlyph($r('sys.symbol.chevron_left'))
          .fontSize(20)
          .fontColor([$r('app.color.ink')])
      }
      .width(BACK_BUTTON_SIZE)
      .height(BACK_BUTTON_SIZE)
      .borderRadius(8)
      .backgroundColor(Color.Transparent)
      .accessibilityText('返回')
      .onClick(this.onBack)
    }
  }

  build() {
    Column() {
      TopBarLayout() {
        Row() {
          this.backButton()
        }

        Text(this.title)
          .textAlign(TextAlign.Center)
          .fontSize(17)
          .fontWeight(600)
          .fontColor($r('app.color.ink'))
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
          .accessibilityText(this.title)

        Row() {
          if (this.trailing) {
            this.trailing()
          }
        }
      }

      Divider()
        .strokeWidth(0.5)
        .color($r('app.color.divider'))
    }
    .width('100%')
    .backgroundColor($r('app.color.surface'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.TOP])
  }
}

const SIDE_PADDING = 6;

/** 三个直接子节点依次为左侧操作、标题、右侧操作。空操作区保留 Row，保持顺序稳定。 */
@ComponentV2
struct TopBarLayout {
  @Require @BuilderParam content: () => void;

  build() {
    this.content()
  }

  onMeasureSize(_self: GeometryInfo, children: Measurable[], constraint: ConstraintSizeOptions): MeasureResult {
    const width = Number(constraint.maxWidth);
    const available = Math.max(0, width - 2 * SIDE_PADDING);
    const leading = children[0].measure({ maxWidth: available, maxHeight: constraint.maxHeight });
    const trailing = children[2].measure({
      maxWidth: Math.max(0, available - leading.width), maxHeight: constraint.maxHeight
    });
    // 优先保留操作区，按较宽一侧对称留白，标题空间不足时收缩到零。
    const inset = Math.max(leading.width, trailing.width);
    const title = children[1].measure({
      maxWidth: Math.max(0, available - 2 * inset), maxHeight: constraint.maxHeight
    });
    const height = Math.max(54, leading.height, title.height, trailing.height);
    return { width, height: Math.min(height, Number(constraint.maxHeight)) };
  }

  onPlaceChildren(self: GeometryInfo, children: Layoutable[], _constraint: ConstraintSizeOptions): void {
    const leading = children[0].measureResult;
    const title = children[1].measureResult;
    const trailing = children[2].measureResult;
    children[0].layout({ x: SIDE_PADDING, y: (self.height - leading.height) / 2 });
    children[1].layout({ x: (self.width - title.width) / 2, y: (self.height - title.height) / 2 });
    children[2].layout({ x: self.width - SIDE_PADDING - trailing.width, y: (self.height - trailing.height) / 2 });
  }
}

@Preview({ title: '首页顶栏 · 浅色', colorMode: 'light' })
@ComponentV2
struct PageTopBarLightPreview {
  build() {
    PageTopBar({ title: '懒人笔记' }) {
      Button('更多')
        .fontColor($r('app.color.ink'))
        .fontSize(15)
        .backgroundColor(Color.Transparent)
    }
  }
}

@Preview({ title: '二级顶栏 · 深色长标题', colorMode: 'dark' })
@ComponentV2
struct PageTopBarDarkPreview {
  build() {
    PageTopBar({ title: '周末旅行计划与沿途值得记录的风景', onBack: () => {} })
  }
}

@Preview({ title: '窄屏顶栏 · 切换编辑状态', colorMode: 'light', width: 300 })
@ComponentV2
struct PageTopBarActionsPreview {
  @Local private editing: boolean = true;

  @Builder
  private action(label: string) {
    Button(label, { type: ButtonType.Normal })
      .fontSize(15)
      .fontColor($r('app.color.link'))
      .padding(0)
      .width(44)
      .height(44)
      .backgroundColor(Color.Transparent)
      .onClick(() => { this.editing = !this.editing; })
  }

  build() {
    PageTopBar({ title: '周末旅行计划与沿途值得记录的风景', onBack: () => {} }) {
      if (this.editing) {
        this.action('取消')
        this.action('完成')
      } else {
        this.action('编辑')
      }
    }
  }
}
