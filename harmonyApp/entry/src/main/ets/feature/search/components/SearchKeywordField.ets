/** 输入和清空操作均交由搜索页更新关键词。 */
@ComponentV2
export struct SearchKeywordField {
  @Param keyword: string = '';
  @Event onUpdateKeyword: (text: string) => void;

  build() {
    Search({ value: this.keyword, placeholder: '搜索笔记内容' })
      .height(56)
      .borderRadius(8)
      .stateStyles({
        normal: {
          .borderColor($r('app.color.divider'))
          .borderWidth(0.5)
        },
        focused: {
          .borderColor($r('app.color.primary'))
          .borderWidth(2)
        }
      })
      .backgroundColor($r('app.color.field'))
      .fontColor($r('app.color.ink'))
      .placeholderColor($r('app.color.muted'))
      .onChange(this.onUpdateKeyword)
  }
}

@Preview({ title: '搜索框 · 浅色', colorMode: 'light' })
@ComponentV2
struct SearchKeywordFieldLightPreview {
  build() {
    SearchKeywordField()
  }
}

@Preview({ title: '搜索框 · 深色', colorMode: 'dark' })
@ComponentV2
struct SearchKeywordFieldDarkPreview {
  build() {
    SearchKeywordField({ keyword: '周末' })
  }
}
