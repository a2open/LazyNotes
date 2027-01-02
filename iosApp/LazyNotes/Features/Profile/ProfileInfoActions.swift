/// 个人信息页的头像与昵称编辑事件。
struct ProfileInfoActions {
    var onPickAvatar: () -> Void = {}
    var onOpenNicknameEditor: () -> Void = {}
    var onUpdateNicknameDraft: (String) -> Void = { _ in }
    /// 丢弃未保存的昵称草稿。
    var onDismissNicknameEditor: () -> Void = {}
    /// 留空保存时恢复默认标题与称呼。
    var onSaveNickname: () -> Void = {}
}
