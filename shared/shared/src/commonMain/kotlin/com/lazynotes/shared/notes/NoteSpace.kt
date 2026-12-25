package com.lazynotes.shared.notes

/** 本地游客固定空间标识。 */
internal const val GUEST_SPACE_ID = "guest"

/** 每个页面创建时固定空间，旧协程不得在切号后改写新账号。 */
internal fun com.lazynotes.shared.account.AccountState?.noteSpace(): NoteSpace =
    if (this == null) NoteSpace.Guest else NoteSpace.Account(userId)

/**
 * 本地单库分空间标识：游客使用固定 [Guest]，已登录账号使用稳定 UID（带前缀避免与游客冲突）。
 * 邮箱与昵称变化不改变空间归属。
 */
internal sealed interface NoteSpace {
    /** 写入数据库 `space_id` 列的稳定字符串键。 */
    val spaceId: String

    /** 仅账号空间产生待同步操作与删除标记，游客空间只写本地。 */
    val syncEnabled: Boolean

    data object Guest : NoteSpace {
        override val spaceId: String = GUEST_SPACE_ID
        override val syncEnabled: Boolean = false
    }

    data class Account(val userId: String) : NoteSpace {
        init {
            require(userId.isNotBlank()) { "账号空间必须使用非空 UID" }
        }

        override val spaceId: String = "account:$userId"
        override val syncEnabled: Boolean = true
    }
}
