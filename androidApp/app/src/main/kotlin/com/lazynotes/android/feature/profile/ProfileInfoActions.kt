package com.lazynotes.android.feature.profile

/** 个人信息页的头像与昵称编辑事件。 */
internal class ProfileInfoActions(
    val onBack: () -> Unit = {},
    val onPickAvatar: () -> Unit = {},
    val onOpenNicknameEditor: () -> Unit = {},
    val onUpdateNicknameDraft: (String) -> Unit = {},
    /** 丢弃未保存的昵称草稿。 */
    val onDismissNicknameEditor: () -> Unit = {},
    /** 留空保存时恢复默认标题与称呼。 */
    val onSaveNickname: () -> Unit = {},
)
