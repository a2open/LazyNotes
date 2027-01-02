package com.lazynotes.android.core.state

import android.app.Application
import com.lazynotes.shared.account.AccountStore

/** 由应用持有进程级账号会话，页面只借用实例，不负责关闭。 */
internal interface AccountStoreOwner {
    /** 未启用账号功能时为空，页面按游客模式运行。 */
    val accountStore: AccountStore?
}

/** 从应用获取共享账号会话；未提供会话的宿主沿用游客模式。 */
internal fun Application.findAccountStore(): AccountStore? =
    (this as? AccountStoreOwner)?.accountStore
